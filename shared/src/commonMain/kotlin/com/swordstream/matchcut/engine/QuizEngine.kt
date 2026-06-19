package com.swordstream.matchcut.engine

import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.db.MatchCutDb
import com.swordstream.matchcut.pack.Pack
import com.swordstream.matchcut.pack.PackQuestion

/** Result of answering one question (drives the reveal in MCG-6). */
data class AnswerResult(
    val questionId: String,
    val chosenOptionId: String,
    val correct: Boolean,
    val correctOptionId: String,
    val elapsedMs: Long,
)

/** Result of a finished session. `localScore` is provisional (server re-scores — MCG-11/39). */
data class SessionResult(
    val sessionId: String,
    val packId: String,
    val packVersion: Int,
    val localScore: Int,
    val total: Int,
    val bestStreak: Int,
    val answers: List<AnswerResult>,
)

/**
 * A single play session over a pack (MCG-38). All ten question types are scored by
 * the same one-correct mechanic — `type` is metadata, never a scoring branch.
 * Answers + timing are persisted to the play store (MCG-36) as they happen; the
 * local-immediate score is computed on device.
 */
class QuizSession internal constructor(
    private val pack: Pack,
    val sessionId: String,
    private val db: MatchCutDb,
    private val now: () -> Long,
) {
    private var index = 0
    private var presentedAt = now()
    private var correctCount = 0
    private var currentStreak = 0
    private var bestStreak = 0
    private val results = mutableListOf<AnswerResult>()

    val total: Int get() = pack.questions.size
    val isFinished: Boolean get() = index >= total
    val streak: Int get() = currentStreak
    /** How many questions have been answered so far (drives the running tally — MCG-165). */
    val answered: Int get() = index
    /** How many of the answered questions were right so far (MCG-165). */
    val correct: Int get() = correctCount

    fun current(): PackQuestion {
        check(!isFinished) { "session finished" }
        return pack.questions[index]
    }

    fun answer(optionId: String): AnswerResult {
        val q = current()
        val correct = optionId == q.correctOptionId
        val elapsed = now() - presentedAt

        db.matchCutQueries.upsertAnswer(
            session_id = sessionId,
            question_id = q.id,
            ordinal = (index + 1).toLong(),
            chosen_option_id = optionId,
            correct = if (correct) 1L else 0L,
            elapsed_ms = elapsed,
        )

        if (correct) {
            correctCount++
            currentStreak++
            bestStreak = maxOf(bestStreak, currentStreak)
        } else {
            currentStreak = 0
        }

        val result = AnswerResult(q.id, optionId, correct, q.correctOptionId, elapsed)
        results += result
        index++
        presentedAt = now()
        return result
    }

    /** Finalise: persist the completed session + update the streak record. */
    fun finish(todayIso: String? = null): SessionResult {
        check(isFinished) { "answer all $total questions before finishing" }
        db.matchCutQueries.completeSession(
            completed_at = now(),
            local_score = correctCount.toLong(),
            id = sessionId,
        )
        // Weekly play streak (MCG-74): consecutive ISO weeks played, derived from the
        // stored last-played date. This is NOT the in-session correct-answer run (that
        // lives on SessionResult.bestStreak / the reveal) — the old code wrote that
        // per-session leftover here and never wrote the date, so the feature never tracked
        // weeks. `current`/`best` are now both the weekly streak.
        val existing = db.matchCutQueries.selectStreak().executeAsOneOrNull()
        val weeklyCurrent = if (todayIso == null) {
            (existing?.current ?: 0L).toInt() // no date to reason about — hold the stored value
        } else {
            CadencePolicy.weeklyStreak(existing?.last_played_date, todayIso, (existing?.current ?: 0L).toInt())
        }
        db.matchCutQueries.upsertStreak(
            current = weeklyCurrent.toLong(),
            best = maxOf(existing?.best ?: 0L, weeklyCurrent.toLong()),
            last_played_date = todayIso ?: existing?.last_played_date,
        )
        return SessionResult(sessionId, pack.id, pack.packVersion, correctCount, total, bestStreak, results.toList())
    }
}

/** Starts play sessions against the local store. */
class QuizEngine(
    private val db: MatchCutDb,
    private val now: () -> Long,
    private val newSessionId: () -> String,
) {
    fun start(pack: Pack): QuizSession {
        val id = newSessionId()
        db.matchCutQueries.insertSession(
            id = id,
            pack_id = pack.id,
            pack_version = pack.packVersion.toLong(),
            started_at = now(),
            completed_at = null,
            local_score = null,
            status = "in_progress",
        )
        return QuizSession(pack, id, db, now)
    }
}
