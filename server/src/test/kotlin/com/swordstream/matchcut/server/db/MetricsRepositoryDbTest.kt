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

        // Funnel mirrors the lifetime totals; paid is blocked (null) until a paid tier exists.
        assertEquals(4, report.funnel.registered)
        assertEquals(4, report.funnel.everPlayed)
        assertEquals(2, report.funnel.named)
        assertEquals(null, report.funnel.paid)
        // Latest week is w2 (the cohort split itself is exercised in its own test).
        assertEquals("w2", report.cohorts.latestPackId)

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

    /**
     * Regression for MCG-186: when a pack is re-published as a new version, the two
     * versions must collapse into a single week, not show up as a bogus v1→v2 retention
     * step. w1 exists as v1 and v2; the only real step is w1→w2.
     */
    @Test
    fun retention_collapses_republished_pack_versions() {
        assumeTrue(DbTestSupport.available)
        val dbUrl = DbTestSupport.freshDatabase("mcg_metrics_republish")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        ds = DbTestSupport.dataSource(dbUrl)
        ds!!.connection.use { c ->
            fun pack(packId: String, version: Int, opens: Instant) =
                c.prepareStatement(
                    "INSERT INTO pack (pack_id, pack_version, title, opens_at, closes_at) VALUES (?,?,?,?,?)",
                ).use { ps ->
                    ps.setString(1, packId); ps.setInt(2, version); ps.setString(3, packId)
                    ps.setTimestamp(4, Timestamp.from(opens)); ps.setTimestamp(5, Timestamp.from(opens.plusSeconds(86400)))
                    ps.executeUpdate()
                }
            fun play(handle: String, packId: String, version: Int) =
                c.prepareStatement(
                    "INSERT INTO submission (handle, pack_id, pack_version, answers, server_score) VALUES (?,?,?,'[]'::jsonb,1)",
                ).use { ps -> ps.setString(1, handle); ps.setString(2, packId); ps.setInt(3, version); ps.executeUpdate() }

            // w1 published, then re-published 5 min later as v2; w2 is the following week.
            pack("w1", 1, w1Open); pack("w1", 2, w1Open.plusSeconds(300)); pack("w2", 1, w2Open)
            // w1 active across both versions = {alice, bob, carol}; w2 = {alice, bob}.
            play("alice", "w1", 1); play("bob", "w1", 1); play("carol", "w1", 1)
            play("alice", "w1", 2) // alice re-played the corrected pack
            play("alice", "w2", 1); play("bob", "w2", 1)
        }

        val report = MetricsRepository(ds!!).report()

        // Exactly one real step — w1→w2 — with no spurious w1 v1→v2 pairing.
        assertEquals(listOf("w1" to "w2"), report.retention.map { it.fromPackId to it.toPackId })
        val step = report.retention.single()
        assertEquals(3, step.base)
        assertEquals(2, step.retained)
        assertEquals(66.7, step.retentionPct, 0.05)
    }

    /**
     * New-vs-returning cohorts (MCG-185): of the players active in the latest week, those
     * whose identity was created on/after that pack opened are "new", the rest "returning"
     * — and an active handle with no identity row also counts as returning.
     */
    @Test
    fun cohorts_split_latest_week_actives_by_created_at() {
        assumeTrue(DbTestSupport.available)
        val dbUrl = DbTestSupport.freshDatabase("mcg_metrics_cohorts")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        ds = DbTestSupport.dataSource(dbUrl)
        ds!!.connection.use { c ->
            fun pack(packId: String, opens: Instant) =
                c.prepareStatement(
                    "INSERT INTO pack (pack_id, pack_version, title, opens_at, closes_at) VALUES (?,1,?,?,?)",
                ).use { ps ->
                    ps.setString(1, packId); ps.setString(2, packId)
                    ps.setTimestamp(3, Timestamp.from(opens)); ps.setTimestamp(4, Timestamp.from(opens.plusSeconds(86400)))
                    ps.executeUpdate()
                }
            fun play(handle: String, packId: String) =
                c.prepareStatement(
                    "INSERT INTO submission (handle, pack_id, pack_version, answers, server_score) VALUES (?,?,1,'[]'::jsonb,1)",
                ).use { ps -> ps.setString(1, handle); ps.setString(2, packId); ps.executeUpdate() }
            fun identity(handle: String, createdAt: Instant) =
                c.prepareStatement("INSERT INTO identity (public_key, handle, created_at) VALUES (?,?,?)").use { ps ->
                    ps.setString(1, "pk-$handle"); ps.setString(2, handle); ps.setTimestamp(3, Timestamp.from(createdAt)); ps.executeUpdate()
                }

            pack("w1", w1Open); pack("w2", w2Open) // w2 is the latest (opens 2026-06-08)
            // All four are active in the latest week.
            listOf("alice", "bob", "carol", "dave").forEach { play(it, "w2") }
            play("alice", "w1") // also played w1 — cohort is by created_at, not prior play
            identity("alice", w1Open)               // registered before w2 opened → returning
            identity("bob", w2Open)                 // registered exactly at open → new (>=)
            identity("carol", w2Open.plusSeconds(3600)) // registered after open → new
            // dave: no identity row → returning
        }

        val cohorts = MetricsRepository(ds!!).report().cohorts
        assertEquals("w2", cohorts.latestPackId)
        assertEquals(2, cohorts.newActive)        // bob, carol
        assertEquals(2, cohorts.returningActive)  // alice (early), dave (no identity)
    }
}
