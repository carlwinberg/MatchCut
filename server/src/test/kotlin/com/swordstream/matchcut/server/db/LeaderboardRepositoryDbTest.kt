package com.swordstream.matchcut.server.db

import com.zaxxer.hikari.HikariDataSource
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Assume.assumeTrue

/**
 * Leaderboard read projection (MCG-59) against a real Postgres: ordering + tiebreak,
 * top-N limit, your-rank present/absent, empty pack.
 */
class LeaderboardRepositoryDbTest {

    private var ds: HikariDataSource? = null
    @AfterTest fun cleanup() { ds?.close() }

    private val pid = "noir_shadows_2026-w23"
    private val now = Instant.parse("2026-06-08T10:00:00Z")

    /** Fresh DB seeded via the write-side repo; a pack row is required by the FK. */
    private fun seed(vararg entries: Triple<String, Int, Long>): LeaderboardRepository {
        val dbUrl = DbTestSupport.freshDatabase("mcg_lb")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        ds = DbTestSupport.dataSource(dbUrl)
        ds!!.connection.use { c ->
            c.prepareStatement(
                "INSERT INTO pack (pack_id, pack_version, title, opens_at, closes_at) VALUES (?,1,'t',?,?)",
            ).use { ps ->
                ps.setString(1, pid)
                ps.setTimestamp(2, java.sql.Timestamp.from(now))
                ps.setTimestamp(3, java.sql.Timestamp.from(now.plusSeconds(86400)))
                ps.executeUpdate()
            }
        }
        val writes = SubmissionRepository(ds!!)
        entries.forEach { (handle, score, elapsed) ->
            writes.upsertLeaderboardEntry(pid, 1, handle, score, elapsed, now)
        }
        return LeaderboardRepository(ds!!)
    }

    @Test
    fun top_is_ordered_by_score_then_time_and_limited() {
        assumeTrue(DbTestSupport.available)
        val repo = seed(
            Triple("alice", 3, 5000),
            Triple("bob", 3, 4000),   // same score, faster → ahead of alice
            Triple("carol", 1, 1000),
        )
        val top = repo.top(pid, 1, limit = 2)
        assertEquals(listOf("bob", "alice"), top.map { it.handle })
        assertEquals(listOf(1, 2), top.map { it.rank })
        assertEquals(2, top.size) // limit respected (carol excluded)
    }

    @Test
    fun standing_reports_rank_or_null() {
        assumeTrue(DbTestSupport.available)
        val repo = seed(
            Triple("alice", 3, 5000),
            Triple("bob", 3, 4000),
            Triple("carol", 1, 1000),
        )
        assertEquals(LeaderboardEntryRank(2, 3), repo.standing(pid, 1, "alice")!!.let { LeaderboardEntryRank(it.rank, it.score) })
        assertEquals(LeaderboardEntryRank(3, 1), repo.standing(pid, 1, "carol")!!.let { LeaderboardEntryRank(it.rank, it.score) })
        assertNull(repo.standing(pid, 1, "nobody"))
    }

    @Test
    fun surfaces_the_chosen_display_name_and_falls_back_to_handle(): Unit {
        assumeTrue(DbTestSupport.available)
        val repo = seed(
            Triple("alice", 3, 4000),
            Triple("bob", 2, 4000), // no name set → display_name stays null
        )
        val identities = IdentityRepository(ds!!)
        identities.setDisplayName("pk-alice", "alice", "Noir Hound")

        // the getter round-trips, and unknown keys are null
        assertEquals("Noir Hound", identities.displayName("pk-alice"))
        assertNull(identities.displayName("pk-unknown"))

        // top() joins the name in; the nameless entry stays null (client falls back to handle)
        val top = repo.top(pid, 1, limit = 20)
        assertEquals("Noir Hound", top.first { it.handle == "alice" }.displayName)
        assertNull(top.first { it.handle == "bob" }.displayName)

        // standing() surfaces it too
        assertEquals("Noir Hound", repo.standing(pid, 1, "alice")!!.displayName)
        assertNull(repo.standing(pid, 1, "bob")!!.displayName)
    }

    @Test
    fun tied_players_get_the_same_rank_in_top_and_standing() {
        // MCG-72: a sequential row counter in top() handed exact ties (same score AND
        // same total time) distinct ranks, while standing()/rankOf use strictly-better
        // count + 1 (ties share a rank). They must now agree.
        assumeTrue(DbTestSupport.available)
        val repo = seed(
            Triple("anna", 5, 2000),   // clear leader → rank 1
            Triple("bea", 3, 4000),    // tied with cleo on (score, time)
            Triple("cleo", 3, 4000),   // tied with bea
            Triple("dan", 1, 9000),    // after the tie
        )

        val top = repo.top(pid, 1, limit = 20)
        // bea/cleo share rank 2 (RANK skips to 4 for dan); handle breaks the display order.
        assertEquals(listOf("anna", "bea", "cleo", "dan"), top.map { it.handle })
        assertEquals(mapOf("anna" to 1, "bea" to 2, "cleo" to 2, "dan" to 4), top.associate { it.handle to it.rank })

        // standing() agrees with the list for the tied pair and the one after.
        assertEquals(2, repo.standing(pid, 1, "bea")!!.rank)
        assertEquals(2, repo.standing(pid, 1, "cleo")!!.rank)
        assertEquals(4, repo.standing(pid, 1, "dan")!!.rank)
    }

    @Test
    fun empty_pack_is_empty() {
        assumeTrue(DbTestSupport.available)
        val repo = seed()
        assertEquals(emptyList(), repo.top(pid, 1, 20))
        assertNull(repo.standing(pid, 1, "alice"))
    }

    private data class LeaderboardEntryRank(val rank: Int, val score: Int)
}
