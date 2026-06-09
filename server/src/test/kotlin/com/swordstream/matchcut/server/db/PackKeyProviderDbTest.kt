package com.swordstream.matchcut.server.db

import com.sun.net.httpserver.HttpServer
import com.swordstream.matchcut.server.pack.PackFetcher
import com.swordstream.matchcut.server.pack.PackKeyProvider
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.net.InetSocketAddress
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Assume.assumeTrue

/**
 * End-to-end pack-key provider (MCG-57) against a real Postgres + an in-process
 * HTTP server serving the fixture pack: load -> key, the Postgres `pack` window row
 * is upserted, and a second load is served from cache (no HTTP).
 *
 * Requires TEST_DATABASE_URL (CI's db job provides it); skipped otherwise.
 */
class PackKeyProviderDbTest {

    private val url = System.getenv("TEST_DATABASE_URL")
    private val user = System.getenv("TEST_DATABASE_USER")
    private val password = System.getenv("TEST_DATABASE_PASSWORD")

    /** Create a fresh empty database so this test never disturbs MigrationsTest's
     *  "fresh DB" assumption on the shared service container (order-independent). */
    private fun freshDatabase(): String {
        val name = "mcg_pack_" + System.nanoTime()
        DriverManager.getConnection(url!!, user, password).use { c ->
            c.createStatement().use { it.executeUpdate("CREATE DATABASE \"$name\"") }
        }
        return url!!.substringBeforeLast('/') + "/" + name
    }

    @Test
    fun loads_key_upserts_window_and_caches() {
        assumeTrue("TEST_DATABASE_URL not set — skipping", url != null)
        val dbUrl = freshDatabase()
        Migrations.migrate(dbUrl, user, password)

        val packBytes = javaClass.getResourceAsStream("/packs/noir_shadows_2026-w23-1.sqlite")!!.readBytes()
        val manifest = javaClass.getResourceAsStream("/packs/manifest.json")!!.readBytes()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/manifest.json") { ex ->
            ex.sendResponseHeaders(200, manifest.size.toLong()); ex.responseBody.use { it.write(manifest) }
        }
        server.createContext("/noir_shadows_2026-w23-1.sqlite") { ex ->
            ex.sendResponseHeaders(200, packBytes.size.toLong()); ex.responseBody.use { it.write(packBytes) }
        }
        server.start()
        val baseUrl = "http://127.0.0.1:${server.address.port}/"

        val ds = HikariDataSource(HikariConfig().apply {
            jdbcUrl = dbUrl; username = user; password = this@PackKeyProviderDbTest.password; maximumPoolSize = 2
        })
        try {
            val provider = PackKeyProvider(PackFetcher(baseUrl), PackRepository(ds))

            val key = provider.keyFor("noir_shadows_2026-w23", 1)
            assertEquals(mapOf("q1" to "a"), key.correctOptionByQuestion)

            // The window row was upserted.
            DriverManager.getConnection(dbUrl, user, password).use { c ->
                c.prepareStatement("SELECT title, opens_at, closes_at FROM pack WHERE pack_id=? AND pack_version=?").use { ps ->
                    ps.setString(1, "noir_shadows_2026-w23"); ps.setInt(2, 1)
                    ps.executeQuery().use { rs ->
                        assertEquals(true, rs.next(), "pack row should exist")
                        assertEquals("Shadows & Venetian Blinds", rs.getString("title"))
                        assertNotNull(rs.getTimestamp("opens_at"))
                        assertNotNull(rs.getTimestamp("closes_at"))
                    }
                }
            }

            // Second load is served from cache — stop the server to prove no HTTP.
            server.stop(0)
            val again = provider.keyFor("noir_shadows_2026-w23", 1)
            assertEquals(key, again)
        } finally {
            ds.close()
            server.stop(0)
        }
    }
}
