package com.swordstream.matchcut.server.integrity

import com.swordstream.matchcut.protocol.AnswerSubmission
import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.server.pack.PackKey
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The default anomaly heuristics (MCG-60) — pure, no DB. */
class AnomalyDetectorTest {

    private val key = PackKey(
        packId = "p", packVersion = 1, title = "t",
        correctOptionByQuestion = mapOf("q1" to "a", "q2" to "b", "q3" to "c"),
        opensAt = Instant.parse("2026-06-05T00:00:00Z"),
        closesAt = Instant.parse("2026-06-12T00:00:00Z"),
    )
    private val detector = AnomalyDetector.Default

    private fun submission(vararg answers: AnswerSubmission) = ScoreSubmission("p", 1, answers.toList())

    @Test
    fun clean_run_is_not_flagged() {
        val s = submission(
            AnswerSubmission("q1", "a", 1200),
            AnswerSubmission("q2", "x", 1500),
            AnswerSubmission("q3", "c", 900),
        )
        assertNull(detector.inspect(s, key))
    }

    @Test
    fun wrong_answer_count_is_flagged() {
        val s = submission(AnswerSubmission("q1", "a", 1000), AnswerSubmission("q2", "b", 1000))
        assertNotNull(detector.inspect(s, key)) // 2 answers, pack has 3
    }

    @Test
    fun duplicate_question_ids_are_flagged() {
        val s = submission(
            AnswerSubmission("q1", "a", 1000),
            AnswerSubmission("q1", "a", 1000),
            AnswerSubmission("q3", "c", 1000),
        )
        assertNotNull(detector.inspect(s, key))
    }

    @Test
    fun implausibly_fast_run_is_flagged() {
        // 3 answers in 300ms total — under MIN_MS_PER_ANSWER * 3.
        val s = submission(
            AnswerSubmission("q1", "a", 100),
            AnswerSubmission("q2", "b", 100),
            AnswerSubmission("q3", "c", 100),
        )
        assertNotNull(detector.inspect(s, key))
    }
}
