package com.swordstream.matchcut

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.swordstream.matchcut.db.MatchCutDb
import kotlin.test.Test
import kotlin.test.assertEquals

/** Exercises the MCG-36 play store against a real (in-memory) SQLite via JDBC. */
class StoreTest {

    private fun freshDb(): MatchCutDb {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MatchCutDb.Schema.create(driver)
        return MatchCutDb(driver)
    }

    @Test
    fun session_and_answers_round_trip() {
        val q = freshDb().matchCutQueries
        q.insertSession("s1", "noir_shadows_2026-w23", 1L, 1000L, null, null, "in_progress")
        q.upsertAnswer("s1", "q1", 1L, "a", 1L, 4200L)
        q.upsertAnswer("s1", "q2", 2L, "c", 0L, 8100L)
        q.completeSession(2000L, 1L, "s1")

        val session = q.selectSession("s1").executeAsOne()
        assertEquals("completed", session.status)
        assertEquals(1L, session.local_score)
        assertEquals(2000L, session.completed_at)

        val answers = q.answersForSession("s1").executeAsList()
        assertEquals(listOf("q1", "q2"), answers.map { it.question_id }) // ordinal order
        assertEquals("a", answers[0].chosen_option_id)
        assertEquals(1L, answers[0].correct)
        assertEquals(4200L, answers[0].elapsed_ms)
        assertEquals(0L, answers[1].correct)
    }

    @Test
    fun streak_upsert() {
        val q = freshDb().matchCutQueries
        q.upsertStreak(3L, 5L, "2026-06-08")
        val s = q.selectStreak().executeAsOne()
        assertEquals(3L, s.current)
        assertEquals(5L, s.best)
        assertEquals("2026-06-08", s.last_played_date)
    }
}
