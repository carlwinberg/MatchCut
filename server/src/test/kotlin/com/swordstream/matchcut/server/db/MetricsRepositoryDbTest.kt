package com.swordstream.matchcut.server.db

import com.zaxxer.hikari.HikariDataSource
import java.sql.Timestamp
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Assume.assumeTrue

/**
 * MetricsRepository (MCG-183) against a real Postgres: weekly-active counts and
 * week-over-week retention over two consecutive packs. Skips when no test DB is wired
 * (mirrors the other *DbTests via DbTestSupport.available).
 */
class MetricsRepositoryDbTest {

    private var ds: HikariDataSource? = null
    @AfterTest fun cleanup() { ds?.close() }

    private val w1Open = Instant.parse("2026-06-01T10:00:00Z")
    private val w2Open = Instant.parse("2026-06-08T10:00:00Z")

    private fun seed(): MetricsRepository {
        val dbUrl = DbTestSupport.freshDatabase("mcg_metrics")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        ds = DbTestSupport.dataSource(dbUrl)
        ds!!.connection.use { c ->
            c.prepareStatement(
                "INSERT INTO pack (pack_id, pack_version, title, opens_at, closes_at) VALUES (?,1,?,?,?)",
            ).use { ps ->
                ps.setString(1, "w1"); ps.setString(2, "Week one")
                ps.setTimestamp(3, Timestamp.from(w1Open)); ps.setTimestamp(4, Timestamp.from(w1Open.plusSeconds(86400)))
                ps.executeUpdate()
            }
            c.prepareStatement(
                "INSERT INTO pack (pack_id, pack_version, title, opens_at, closes_at) VALUES (?,1,?,?,?)",
            ).use { ps ->
                ps.setString(1, "w2"); ps.setString(2, "Week two")
                ps.setTimestamp(3, Timestamp.from(w2Open)); ps.setTimestamp(4, Timestamp.from(w2Open.plusSeconds(86400)))
                ps.executeUpdate()
            }
            // w1: alice, bob, carol — w2: alice, bob, dave → 2 of 3 retained (66.7%).
            fun play(handle: String, pack: String, score: Int) =
                c.prepareStatement(
                    "INSERT INTO submission (handle, pack_id, pack_version, answers, server_score) VALUES (?,?,1,'[]'::jsonb,?)",
                ).use { ps -> ps.setString(1, handle); ps.setString(2, pack); ps.setInt(3, score); ps.executeUpdate() }
            listOf("alice" to 3, "bob" to 2, "carol" to 1).forEach { play(it.first, "w1", it.second) }
            listOf("alice" to 2, "bob" to 3, "dave" to 1).forEach { play(it.first, "w2", it.second) }
            // identities: 4 registered, 2 named.
            fun identity(handle: String, name: String?) =
                c.prepareStatement("INSERT INTO identity (public_key, handle, display_name) VALUES (?,?,?)").use { ps ->
                    ps.setString(1, "pk-$handle"); ps.setString(2, handle); ps.setString(3, name); ps.executeUpdate()
                }
            identity("alice", "Alice"); identity("bob", "Bob"); identity("carol", null); identity("dave", null)
        }
        return MetricsRepository(ds!!)
    }

    @Test
    fun totals_weekly_active_and_retention() {
        assumeTrue(DbTestSupport.available)
        val report = seed().report()

        assertEquals(4, report.totals.registeredPlayers)
        assertEquals(4, report.totals.everPlayed)
        assertEquals(2, report.totals.namedPlayers)

        assertEquals(listOf("w1", "w2"), report.weeks.map { it.packId })
        assertEquals(listOf(3, 3), report.weeks.map { it.activePlayers })

        assertEquals(1, report.retention.size)
        val step = report.retention.single()
        assertEquals("w1", step.fromPackId)
        assertEquals("w2", step.toPackId)
        assertEquals(3, step.base)
        assertEquals(2, step.retained)
        assertEquals(66.7, step.retentionPct, 0.05)
    }
}
