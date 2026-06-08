package com.swordstream.matchcut.server.db

import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/**
 * Verifies the migration applies cleanly to a FRESH Postgres and is idempotent.
 *
 * Requires a real Postgres: `TEST_DATABASE_URL` (jdbc URL) + optional
 * `TEST_DATABASE_USER` / `TEST_DATABASE_PASSWORD`. When unset the test is skipped
 * (so the plain `:server:build` with no DB stays green); CI's `migrations` job
 * provides an ephemeral Postgres service container so it actually runs there.
 */
class MigrationsTest {

    private val url = System.getenv("TEST_DATABASE_URL")
    private val user = System.getenv("TEST_DATABASE_USER")
    private val password = System.getenv("TEST_DATABASE_PASSWORD")

    @Test
    fun migrationAppliesCleanlyAndIsIdempotent() {
        assumeTrue("TEST_DATABASE_URL not set — skipping DB migration test", url != null)
        val jdbcUrl = url!!

        // First run on a fresh DB applies V1.
        val applied = Migrations.migrate(jdbcUrl, user, password)
        assertTrue(applied >= 1, "expected ≥1 migration applied on a fresh DB, got $applied")

        // Second run is a no-op — idempotent.
        val again = Migrations.migrate(jdbcUrl, user, password)
        assertEquals(0, again, "re-running migrate should apply nothing")

        // The expected tables exist.
        DriverManager.getConnection(jdbcUrl, user, password).use { conn ->
            val tables = mutableSetOf<String>()
            conn.metaData.getTables(null, "public", "%", arrayOf("TABLE")).use { rs ->
                while (rs.next()) tables += rs.getString("TABLE_NAME")
            }
            assertTrue(
                tables.containsAll(listOf("pack", "submission", "leaderboard_entry")),
                "expected pack/submission/leaderboard_entry, found: $tables",
            )
        }
    }
}
