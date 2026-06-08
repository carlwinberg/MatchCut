package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.server.config.AppConfig
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import javax.sql.DataSource

/**
 * Build a HikariCP pool to the managed Postgres (MCG-51) from [AppConfig] (MCG-54).
 *
 * Sized small for a low-traffic, scale-to-zero serverless container. Crucially
 * `initializationFailTimeout = -1`: the pool does NOT fail construction if the DB
 * is briefly unreachable at boot — the container still starts and `/ready` reports
 * the outage, rather than crash-looping.
 */
fun AppConfig.toDataSource(): HikariDataSource {
    val cfg = HikariConfig().apply {
        jdbcUrl = databaseUrl
        username = databaseUser
        password = databasePassword
        poolName = "matchcut"
        maximumPoolSize = 5
        minimumIdle = 0
        connectionTimeout = 10_000
        initializationFailTimeout = -1
    }
    return HikariDataSource(cfg)
}

/**
 * True when a pooled connection is obtainable and valid within [timeoutSeconds].
 * Backs the `/ready` readiness probe; never throws.
 */
fun DataSource.isHealthy(timeoutSeconds: Int = 2): Boolean =
    try {
        connection.use { it.isValid(timeoutSeconds) }
    } catch (_: Exception) {
        false
    }
