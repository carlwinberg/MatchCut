package com.swordstream.matchcut

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.swordstream.matchcut.db.MatchCutDb
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.pack.Pack
import com.swordstream.matchcut.pack.PackOption
import com.swordstream.matchcut.pack.PackQuestion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuizEngineTest {

    private fun freshDb(): MatchCutDb {
        val d = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MatchCutDb.Schema.create(d)
        return MatchCutDb(d)
    }

    private fun q(id: String, correct: String, type: String) = PackQuestion(
        id = id, type = type, difficulty = 1, prompt = "?", explanation = "e", source = "s", entity = null,
        options = listOf(
            PackOption("a", "A", correct == "a", 1),
            PackOption("b", "B", correct == "b", 2),
        ),
    )

    // Mixed types to prove routing is uniform (no per-type scoring branch).
    private fun pack() = Pack(
        id = "noir_shadows_2026-w23", packVersion = 1, title = "T", theme = "film-noir",
        releaseDate = "2026-06-05", leaderboardOpens = "2026-06-05", leaderboardCloses = "2026-06-12",
        questions = listOf(q("q1", "a", "scene"), q("q2", "b", "connection"), q("q3", "a", "partnership")),
    )

    @Test
    fun full_session_scores_streaks_and_persists() {
        val db = freshDb()
        var clock = 0L
        val engine = QuizEngine(db, now = { clock += 1000; clock }, newSessionId = { "s1" })

        val s = engine.start(pack())
        assertEquals(3, s.total)

        val r1 = s.answer("a"); assertTrue(r1.correct); assertEquals(1, s.streak)          // q1 correct
        val r2 = s.answer("a"); assertFalse(r2.correct)                                     // q2 wrong
        assertEquals("b", r2.correctOptionId); assertEquals(0, s.streak)                    // streak resets, reveal key
        s.answer("a")                                                                       // q3 correct
        assertTrue(s.isFinished)

        val result = s.finish(todayIso = "2026-06-08")
        assertEquals(2, result.localScore)   // 2 of 3
        assertEquals(3, result.total)
        assertEquals(1, result.bestStreak)   // best run = 1

        val session = db.matchCutQueries.selectSession("s1").executeAsOne()
        assertEquals("completed", session.status)
        assertEquals(2L, session.local_score)

        val answers = db.matchCutQueries.answersForSession("s1").executeAsList()
        assertEquals(listOf("q1", "q2", "q3"), answers.map { it.question_id }) // ordinal order
        assertTrue(answers.all { it.elapsed_ms > 0 })

        val streak = db.matchCutQueries.selectStreak().executeAsOne()
        assertEquals(1L, streak.best)
        assertEquals("2026-06-08", streak.last_played_date)
    }

    @Test
    fun weekly_streak_advances_across_consecutive_weeks_and_resets_on_a_gap() {
        val db = freshDb()
        var clock = 0L
        var n = 0
        val engine = QuizEngine(db, now = { clock += 1000; clock }, newSessionId = { "s${n++}" })

        fun play(today: String) {
            val s = engine.start(pack())
            repeat(s.total) { s.answer("a") } // answers don't matter to the weekly streak
            s.finish(todayIso = today)
        }
        fun streak() = db.matchCutQueries.selectStreak().executeAsOne()

        play("2026-06-01")                       // first play → 1
        assertEquals(1L, streak().current)
        assertEquals("2026-06-01", streak().last_played_date) // date is actually written now

        play("2026-06-08")                       // consecutive ISO week → 2
        assertEquals(2L, streak().current)

        play("2026-06-22")                       // skipped a week → reset to 1
        assertEquals(1L, streak().current)
        assertEquals(2L, streak().best)          // best weekly streak retained
        assertEquals("2026-06-22", streak().last_played_date)
    }

    @Test
    fun running_counts_track_right_and_wrong_so_far() {
        val db = freshDb()
        var clock = 0L
        val engine = QuizEngine(db, now = { clock += 1000; clock }, newSessionId = { "s1" })

        val s = engine.start(pack())
        assertEquals(0, s.answered) // nothing answered yet
        assertEquals(0, s.correct)

        s.answer("a") // q1 correct
        assertEquals(1, s.answered); assertEquals(1, s.correct)
        s.answer("a") // q2 wrong (correct is "b")
        assertEquals(2, s.answered); assertEquals(1, s.correct) // 1 right, 1 wrong so far
        s.answer("a") // q3 correct
        assertEquals(3, s.answered); assertEquals(2, s.correct) // 2 right, 1 wrong
    }
}
