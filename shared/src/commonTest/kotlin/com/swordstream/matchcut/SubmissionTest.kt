package com.swordstream.matchcut

import com.swordstream.matchcut.data.AppJson
import com.swordstream.matchcut.engine.AnswerResult
import com.swordstream.matchcut.engine.SessionResult
import com.swordstream.matchcut.engine.SessionScore
import com.swordstream.matchcut.engine.toSubmission
import com.swordstream.matchcut.protocol.ScoreSubmission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubmissionTest {

    private fun finishedSession() = SessionResult(
        sessionId = "s1",
        packId = "noir_shadows_2026-w23",
        packVersion = 1,
        localScore = 2,
        total = 3,
        bestStreak = 1,
        answers = listOf(
            AnswerResult("q1", "a", correct = true, correctOptionId = "a", elapsedMs = 1000),
            AnswerResult("q2", "a", correct = false, correctOptionId = "b", elapsedMs = 2000),
            AnswerResult("q3", "a", correct = true, correctOptionId = "a", elapsedMs = 3000),
        ),
    )

    @Test
    fun submission_carries_answers_and_timing_but_no_score() {
        val sub = finishedSession().toSubmission()
        assertEquals("noir_shadows_2026-w23", sub.packId)
        assertEquals(1, sub.packVersion)
        assertEquals(listOf("q1", "q2", "q3"), sub.answers.map { it.questionId })
        assertEquals(listOf("a", "a", "a"), sub.answers.map { it.chosenOptionId })
        assertEquals(listOf(1000L, 2000L, 3000L), sub.answers.map { it.elapsedMs })

        // The wire form carries answers + timing, never a score.
        val json = AppJson.encodeToString(ScoreSubmission.serializer(), sub)
        assertFalse(json.contains("score"), "submission must not include a client score: $json")
        assertEquals(sub, AppJson.decodeFromString(ScoreSubmission.serializer(), json))
    }

    @Test
    fun provisional_local_reconciles_to_server_authoritative() {
        val provisional = SessionScore.Provisional(local = 2)
        assertEquals(2, provisional.display)
        assertFalse(provisional.isConfirmed)

        // Server re-scores against the pack key and returns the authoritative value.
        val confirmed = provisional.confirm(authoritative = 3)
        assertEquals(3, confirmed.display)      // leaderboard uses the server value
        assertTrue(confirmed.isConfirmed)
        assertEquals(2, confirmed.local)        // local kept for reference
    }
}
