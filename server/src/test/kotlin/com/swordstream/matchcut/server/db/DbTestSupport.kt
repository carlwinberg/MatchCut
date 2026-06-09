package com.swordstream.matchcut.server.db

import com.sun.net.httpserver.HttpServer
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.net.InetSocketAddress
import java.sql.DriverManager

/**
 * Shared support for DB-backed server tests. Each test gets its OWN fresh database
 * (so order doesn't matter and MigrationsTest's "fresh DB" assumption holds), plus
 * an in-process HTTP server that serves the real fixture pack.
 *
 * Requires TEST_DATABASE_URL (CI's db-tests job provides it); tests skip otherwise.
 */
object DbTestSupport {
    val baseUrl: String? = System.getenv("TEST_DATABASE_URL")
    val user: String? = System.getenv("TEST_DATABASE_USER")
    val password: String? = System.getenv("TEST_DATABASE_PASSWORD")
    val available: Boolean get() = baseUrl != null

    /** Create a fresh empty database; returns its JDBC URL. */
    fun freshDatabase(prefix: String): String {
        val name = "${prefix}_${System.nanoTime()}"
        DriverManager.getConnection(baseUrl!!, user, password).use { c ->
            c.createStatement().use { it.executeUpdate("CREATE DATABASE \"$name\"") }
        }
        return baseUrl!!.substringBeforeLast('/') + "/" + name
    }

    fun dataSource(jdbcUrl: String): HikariDataSource =
        HikariDataSource(HikariConfig().apply {
            this.jdbcUrl = jdbcUrl
            username = user
            password = DbTestSupport.password
            maximumPoolSize = 2
        })

    /** Start an in-process HTTP server serving the fixture manifest + pack. Returns (server, baseUrl). */
    fun startPackServer(): Pair<HttpServer, String> {
        val cl = DbTestSupport::class.java
        val manifest = cl.getResourceAsStream("/packs/manifest.json")!!.readBytes()
        val pack = cl.getResourceAsStream("/packs/noir_shadows_2026-w23-1.sqlite")!!.readBytes()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/manifest.json") { ex ->
            ex.sendResponseHeaders(200, manifest.size.toLong()); ex.responseBody.use { it.write(manifest) }
        }
        server.createContext("/noir_shadows_2026-w23-1.sqlite") { ex ->
            ex.sendResponseHeaders(200, pack.size.toLong()); ex.responseBody.use { it.write(pack) }
        }
        server.start()
        return server to "http://127.0.0.1:${server.address.port}/"
    }
}
