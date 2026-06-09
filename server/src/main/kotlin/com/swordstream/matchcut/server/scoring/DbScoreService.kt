package com.swordstream.matchcut.server.scoring

import com.swordstream.matchcut.protocol.AnswerSubmission
import com.swordstream.matchcut.protocol.ScoreResult
import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.server.db.SubmissionRepository
import com.swordstream.matchcut.server.pack.PackKeyProvider
import com.swordstream.matchcut.server.pack.PackNotFoundException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * The authoritative soft-board scorer (MCG-58): re-scores the submitted answers
 * against the pack key (the server is the ONLY source of the score), enforces the
 * server-authoritative window, and records the submission + leaderboard projection.
 */
class DbScoreService(
    private val packKeys: PackKeyProvider,
    private val submissions: SubmissionRepository,
) : ScoreService {

    private val json = Json

    override fun submit(handle: String, submission: ScoreSubmission, now: Instant): ScoreOutcome {
        val key = try {
            packKeys.keyFor(submission.packId, submission.packVersion)
        } catch (_: PackNotFoundException) {
            return ScoreOutcome.UnknownPack
        }

        if (!key.isOpenAt(now)) return ScoreOutcome.WindowClosed

        // Re-score against the key — unknown question/option ids simply don't match.
        val score = key.score(submission.answers.map { it.questionId to it.chosenOptionId })
        val totalElapsedMs = submission.answers.sumOf { it.elapsedMs }
        val answersJson = json.encodeToString(ListSerializer(AnswerSubmission.serializer()), submission.answers)

        submissions.upsertSubmission(
            handle = handle,
            packId = submission.packId,
            packVersion = submission.packVersion,
            answersJson = answersJson,
            serverScore = score,
            submittedAt = now,
        )
        submissions.upsertLeaderboardEntry(
            packId = submission.packId,
            packVersion = submission.packVersion,
            handle = handle,
            score = score,
            totalElapsedMs = totalElapsedMs,
            updatedAt = now,
        )
        val rank = submissions.rankOf(submission.packId, submission.packVersion, score, totalElapsedMs)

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
}
