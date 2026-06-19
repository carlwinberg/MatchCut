package com.swordstream.matchcut.server.db

import com.swordstream.matchcut.protocol.AnswerSubmission
import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.server.pack.PackFetcher
import com.swordstream.matchcut.server.pack.PackKeyProvider
import com.swordstream.matchcut.server.scoring.DbScoreService
import com.swordstream.matchcut.server.scoring.ScoreOutcome
import com.zaxxer.hikari.HikariDataSource
import com.sun.net.httpserver.HttpServer
import java.time.Instant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Assume.assumeTrue

/**
 * The soft-board engine end to end (MCG-58) against a real Postgres + the real
 * fixture pack key: re-scoring, ranking across players, the server-authoritative
 * window, unknown packs, and idempotent re-submit.
 */
class ScoreServiceDbTest {

    private val openNow = Instant.parse("2026-06-08T10:00:00Z")    // inside 2026-06-05..06-12
    private val closingDay = Instant.parse("2026-06-12T12:00:00Z") // the authored closing day (MCG-88)
    private val afterClose = Instant.parse("2026-07-01T00:00:00Z") // after the window

    private var server: HttpServer? = null
    private var ds: HikariDataSource? = null

    @AfterTest fun cleanup() { server?.stop(0); ds?.close() }

    private fun service(): DbScoreService {
        val dbUrl = DbTestSupport.freshDatabase("mcg_score")
        Migrations.migrate(dbUrl, DbTestSupport.user, DbTestSupport.password)
        val (srv, baseUrl) = DbTestSupport.startPackServer()
        server = srv
        ds = DbTestSupport.dataSource(dbUrl)
        val provider = PackKeyProvider(PackFetcher(baseUrl), PackRepository(ds!!))
        return DbScoreService(provider, SubmissionRepository(ds!!))
    }

    private fun sub(option: String, elapsedMs: Long) = ScoreSubmission(
        packId = "noir_shadows_2026-w23",
        packVersion = 1,
        answers = listOf(AnswerSubmission("q1", option, elapsedMs)),
    )

    private fun count(sql: String): Int =
        ds!!.connection.use { c -> c.createStatement().use { st -> st.executeQuery(sql).use { it.next(); it.getInt(1) } } }

    @Test
    fun rescores_persists_and_ranks_across_players() {
        assumeTrue(DbTestSupport.available)
        val svc = service()

        // Correct answer, fastest → score 1, rank 1.
        val a = svc.submit("alice", sub("a", 1000), openNow)
        assertEquals(ScoreOutcome.Scored::class, a::class)
        a as ScoreOutcome.Scored
        assertEquals(1, a.result.score); assertEquals(1, a.result.total); assertEquals(1, a.result.rank)

        // Wrong answer → score 0, below Alice → rank 2.
        val b = svc.submit("bob", sub("b", 500), openNow) as ScoreOutcome.Scored
        assertEquals(0, b.result.score); assertEquals(2, b.result.rank)

        // Correct but slower than Alice → same score, loses the tiebreak → rank 2 (Bob drops to 3).
        val c = svc.submit("carol", sub("a", 2000), openNow) as ScoreOutcome.Scored
        assertEquals(1, c.result.score); assertEquals(2, c.result.rank)

        assertEquals(3, count("SELECT count(*) FROM submission"))
        assertEquals(3, count("SELECT count(*) FROM leaderboard_entry"))
        // Alice's row carries the server score + timing.
        assertEquals(1, count("SELECT server_score FROM submission WHERE handle='alice'"))
        assertEquals(1000, count("SELECT total_elapsed_ms FROM leaderboard_entry WHERE handle='alice'"))
    }

    @Test
    fun accepts_a_run_on_the_closing_day() {
        // MCG-88: the client offers play all of the closing day; a submit then must score,
        // not 409. Before the fix this was rejected at the closing day's 00:00 boundary.
        assumeTrue(DbTestSupport.available)
        val svc = service()
        val outcome = svc.submit("alice", sub("a", 1000), closingDay)
        assertEquals(ScoreOutcome.Scored::class, outcome::class)
        assertEquals(1, count("SELECT count(*) FROM leaderboard_entry WHERE handle='alice'"))
    }

    @Test
    fun rejects_outside_the_window_and_writes_nothing() {
        assumeTrue(DbTestSupport.available)
        val svc = service()
        assertEquals(ScoreOutcome.WindowClosed, svc.submit("alice", sub("a", 1000), afterClose))
        assertEquals(0, count("SELECT count(*) FROM submission"))
        assertEquals(0, count("SELECT count(*) FROM leaderboard_entry"))
    }

    @Test
    fun unknown_pack_is_reported() {
        assumeTrue(DbTestSupport.available)
        val svc = service()
        val outcome = svc.submit(
            "alice",
            ScoreSubmission("does-not-exist", 1, listOf(AnswerSubmission("q1", "a", 10))),
            openNow,
        )
        assertEquals(ScoreOutcome.UnknownPack, outcome)
    }

    @Test
    fun flagged_run_is_withheld_from_board_but_scored() {
        assumeTrue(DbTestSupport.available)
        val svc = service()

        // First a clean run → on the board.
        svc.submit("alice", sub("a", 1000), openNow)
        assertEquals(1, count("SELECT count(*) FROM leaderboard_entry WHERE handle='alice'"))

        // Then an implausibly fast run (100ms < 500 floor) → flagged: still scored +
        // stored, but withheld from the board (and the prior entry removed). rank 0.
        val flagged = svc.submit("alice", sub("a", 100), openNow) as ScoreOutcome.Scored
        assertEquals(1, flagged.result.score)        // still re-scored
        assertEquals(0, flagged.result.rank)         // unranked
        assertEquals(1, count("SELECT count(*) FROM submission WHERE handle='alice' AND flagged"))
        assertEquals(0, count("SELECT count(*) FROM leaderboard_entry WHERE handle='alice'"))
    }

    @Test
    fun rejects_negative_elapsed_ms_and_writes_nothing() {
        assumeTrue(DbTestSupport.available)
        val svc = service()
        // A negative timing would game the "lowest total_elapsed_ms wins" tiebreak.
        val outcome = svc.submit("mallory", sub("a", -1_000_000), openNow)
        assertEquals(ScoreOutcome.Invalid::class, outcome::class)
        assertEquals(0, count("SELECT count(*) FROM submission"))
        assertEquals(0, count("SELECT count(*) FROM leaderboard_entry"))
    }

    @Test
    fun rejects_duplicate_question_ids_so_score_cannot_exceed_total() {
        assumeTrue(DbTestSupport.available)
        val svc = service()
        // Same correct answer twice would otherwise score 2 for a 1-question pack.
        val dup = ScoreSubmission(
            packId = "noir_shadows_2026-w23",
            packVersion = 1,
            answers = listOf(AnswerSubmission("q1", "a", 1000), AnswerSubmission("q1", "a", 1000)),
        )
        val outcome = svc.submit("mallory", dup, openNow)
        assertEquals(ScoreOutcome.Invalid::class, outcome::class)
        assertEquals(0, count("SELECT count(*) FROM submission"))
    }

    @Test
    fun rejects_unknown_question_id() {
        assumeTrue(DbTestSupport.available)
        val svc = service()
        val outcome = svc.submit(
            "mallory",
            ScoreSubmission("noir_shadows_2026-w23", 1, listOf(AnswerSubmission("q99", "a", 1000))),
            openNow,
        )
        assertEquals(ScoreOutcome.Invalid::class, outcome::class)
        assertEquals(0, count("SELECT count(*) FROM submission"))
    }

    @Test
    fun resubmit_is_idempotent_one_row_latest_wins() {
        assumeTrue(DbTestSupport.available)
        val svc = service()
        svc.submit("alice", sub("b", 800), openNow)   // first: wrong, score 0
        val second = svc.submit("alice", sub("a", 900), openNow) as ScoreOutcome.Scored // re-submit: correct
        assertEquals(1, second.result.score)
        assertEquals(1, count("SELECT count(*) FROM submission WHERE handle='alice'"))
        assertEquals(1, count("SELECT count(*) FROM leaderboard_entry WHERE handle='alice'"))
        assertEquals(1, count("SELECT server_score FROM submission WHERE handle='alice'"))
    }
}
