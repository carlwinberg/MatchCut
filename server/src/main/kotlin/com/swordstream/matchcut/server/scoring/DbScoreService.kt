package com.swordstream.matchcut.server.scoring

import com.swordstream.matchcut.protocol.AnswerSubmission
import com.swordstream.matchcut.protocol.ScoreResult
import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.server.db.SubmissionRepository
import com.swordstream.matchcut.server.integrity.AnomalyDetector
import com.swordstream.matchcut.server.pack.PackKey
import com.swordstream.matchcut.server.pack.PackKeyProvider
import com.swordstream.matchcut.server.pack.PackNotFoundException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant

/** Rank sentinel for a run withheld from the public board by the integrity layer (MCG-60). */
private const val RANK_UNRANKED = 0

/**
 * The authoritative soft-board scorer (MCG-58): re-scores the submitted answers
 * against the pack key (the server is the ONLY source of the score), enforces the
 * server-authoritative window, records the submission, and — for clean runs —
 * updates the leaderboard projection. The integrity layer (MCG-60) flags anomalous
 * runs and withholds them from the public board without blocking play.
 */
class DbScoreService(
    private val packKeys: PackKeyProvider,
    private val submissions: SubmissionRepository,
    private val anomalies: AnomalyDetector = AnomalyDetector.Default,
) : ScoreService {

    private val json = Json

    override fun submit(handle: String, submission: ScoreSubmission, now: Instant): ScoreOutcome {
        val key = try {
            packKeys.keyFor(submission.packId, submission.packVersion)
        } catch (_: PackNotFoundException) {
            return ScoreOutcome.UnknownPack
        }

        // Validate the submission shape before scoring/persisting (MCG-70). The soft
        // board excuses anti-cheat, but malformed input still corrupts data integrity:
        // a negative elapsedMs games the "lowest total_elapsed_ms wins" tiebreak, and
        // duplicate question ids let the score exceed the pack's question count.
        validate(submission, key)?.let { return ScoreOutcome.Invalid(it) }

        if (!key.isOpenAt(now)) return ScoreOutcome.WindowClosed

        // Re-score against the key. Validation above guarantees unique, in-pack
        // question ids, so the count of matches can never exceed key.questionCount.
        val score = key.score(submission.answers.map { it.questionId to it.chosenOptionId })
        val totalElapsedMs = submission.answers.sumOf { it.elapsedMs }
        val answersJson = json.encodeToString(ListSerializer(AnswerSubmission.serializer()), submission.answers)
        val flag = anomalies.inspect(submission, key)

        // The submission is ALWAYS stored (the player keeps their score + reveal).
        submissions.upsertSubmission(
            handle = handle,
            packId = submission.packId,
            packVersion = submission.packVersion,
            answersJson = answersJson,
            serverScore = score,
            submittedAt = now,
            flagged = flag != null,
            flagReason = flag,
        )

        // Flagged runs are withheld from the public ranking (and any prior clean
        // entry for this handle is removed); clean runs join the board.
        val rank = if (flag == null) {
            submissions.upsertLeaderboardEntry(
                packId = submission.packId,
                packVersion = submission.packVersion,
                handle = handle,
                score = score,
                totalElapsedMs = totalElapsedMs,
                updatedAt = now,
            )
            submissions.rankOf(submission.packId, submission.packVersion, score, totalElapsedMs)
        } else {
            submissions.deleteLeaderboardEntry(submission.packId, submission.packVersion, handle)
            RANK_UNRANKED
        }

        return ScoreOutcome.Scored(
            ScoreResult(
                packId = submission.packId,
                packVersion = submission.packVersion,
                score = score,
                total = key.questionCount,
                rank = rank,
            ),
        )
    }

    /** @return a short reason if the submission is structurally invalid, else null. */
    private fun validate(submission: ScoreSubmission, key: PackKey): String? {
        val questionIds = submission.answers.map { it.questionId }
        return when {
            submission.answers.any { it.elapsedMs < 0 } ->
                "elapsedMs must be non-negative"
            questionIds.toSet().size != questionIds.size ->
                "duplicate question ids"
            questionIds.any { it !in key.correctOptionByQuestion } ->
                "unknown question id for pack"
            else -> null
        }
    }
}
