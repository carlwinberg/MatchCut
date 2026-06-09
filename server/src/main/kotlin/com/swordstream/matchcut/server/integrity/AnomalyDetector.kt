package com.swordstream.matchcut.server.integrity

import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.server.pack.PackKey

/**
 * Light, honest-player-safe anomaly detection for the soft board (MCG-60).
 *
 * Deliberately NOT a fraud system: the live-week answer key ships on-device (so
 * offline reveal works), so the board is built for honest players, not made
 * cheat-proof. A detected anomaly only WITHHOLDS the run from the public ranking —
 * it never blocks play, errors the client, or withholds the key.
 */
fun interface AnomalyDetector {
    /** @return a short reason if the submission looks anomalous, else null (clean). */
    fun inspect(submission: ScoreSubmission, key: PackKey): String?

    companion object {
        /** A human can't read a prompt + options and answer faster than this. */
        const val MIN_MS_PER_ANSWER = 500L

        /** The default heuristics. Conservative on purpose — false positives cost honest players. */
        val Default = AnomalyDetector { submission, key ->
            val answers = submission.answers
            val questionIds = answers.map { it.questionId }
            val total = answers.sumOf { it.elapsedMs }
            when {
                answers.size != key.questionCount ->
                    "answer count ${answers.size} != pack question count ${key.questionCount}"
                questionIds.toSet().size != questionIds.size ->
                    "duplicate question ids"
                total < MIN_MS_PER_ANSWER * key.questionCount ->
                    "implausibly fast: ${total}ms for ${key.questionCount} answers"
                else -> null
            }
        }
    }
}
