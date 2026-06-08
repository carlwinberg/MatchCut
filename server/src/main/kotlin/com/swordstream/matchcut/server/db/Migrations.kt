package com.swordstream.matchcut.server.db

import org.flywaydb.core.Flyway

/**
 * Flyway-backed schema migrations for the score backend (MCG-52).
 *
 * Versioned SQL migrations live in `resources/db/migration` (`V1__…`, `V2__…`).
 * Flyway records applied versions in `flyway_schema_history`, so [migrate] is
 * idempotent: a no-op once the DB is up to date.
 */
object Migrations {

    /**
     * Apply all pending migrations to [jdbcUrl] (a `jdbc:postgresql://host:port/db`
     * URL). [user]/[password] may be null when embedded in the URL.
     *
     * @return the number of migrations executed this run (0 when already up to date).
     */
    fun migrate(jdbcUrl: String, user: String?, password: String?): Int {
        val flyway = Flyway.configure()
            .dataSource(jdbcUrl, user, password)
            .locations("classpath:db/migration")
            .loggers("slf4j")
            .load()
        return flyway.migrate().migrationsExecuted
    }
}

/**
 * Standalone migration entrypoint for CI/local use and the deploy pipeline (MCG-55).
 * Reads a JDBC URL from `DATABASE_URL`; credentials from `DATABASE_USER` /
 * `DATABASE_PASSWORD` (or embedded in the URL).
 */
fun main() {
    val url = System.getenv("DATABASE_URL")
        ?: error("DATABASE_URL not set (expected a jdbc:postgresql://… URL)")
    val applied = Migrations.migrate(
        jdbcUrl = url,
        user = System.getenv("DATABASE_USER"),
        password = System.getenv("DATABASE_PASSWORD"),
    )
    println("Flyway: applied $applied migration(s); schema up to date.")
}
