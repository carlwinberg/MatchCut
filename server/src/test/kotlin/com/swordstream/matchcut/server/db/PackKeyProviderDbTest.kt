package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.server.pack.PackFetcher
import com.swordstream.matchcut.server.pack.PackKeyProvider
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Assume.assumeTrue

/**
 * End-to-end pack-key provider (MCG-57) against a real Postgres + an in-process
 * HTTP server serving the fixture pack: load → key, the Postgres `pack` window row
 * is upserted, and a second load is served from cache (no HTTP).
 */
class PackKeyProviderDbTest {

    @Test
    fun loads_key_upserts_window_and_caches() {
        assumeTrue("TEST_DATABASE_URL not set — skipping", DbTestSupport.available)
        val dbUrl = DbTestSupport.freshDatabase("mcg_pack")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)

        val (server, baseUrl) = DbTestSupport.startPackServer()
        val ds = DbTestSupport.dataSource(dbUrl)
        try {
            val provider = PackKeyProvider(PackFetcher(baseUrl), PackRepository(ds))

            val key = provider.keyFor("noir_shadows_2026-w23", 1)
            assertEquals(mapOf("q1" to "a"), key.correctOptionByQuestion)

            DriverManager.getConnection(dbUrl, DbTestSupport.user, DbTestSupport.password).use { c ->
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
            assertEquals(key, provider.keyFor("noir_shadows_2026-w23", 1))
        } finally {
            ds.close()
            server.stop(0)
        }
    }
}
