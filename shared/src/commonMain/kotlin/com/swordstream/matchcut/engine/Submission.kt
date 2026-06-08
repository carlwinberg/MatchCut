package com.swordstream.matchcut.engine

import kotlinx.serialization.Serializable

@Serializable
data class AnswerSubmission(
    val questionId: String,
    val chosenOptionId: String,
    val elapsedMs: Long,
)

/**
 * What the client POSTs to the score API (MCG-11): the ordered answers + timing,
 * and **never a score**. The server re-scores against the pack key — a posted
 * score is never trusted (the soft-board invariant).
 */
@Serializable
data class ScoreSubmission(
    val packId: String,
    val packVersion: Int,
    val answers: List<AnswerSubmission>,
)

/** Build the submission from a finished session — answers + timing only. */
fun SessionResult.toSubmission(): ScoreSubmission = ScoreSubmission(
    packId = packId,
    packVersion = packVersion,
    answers = answers.map { AnswerSubmission(it.questionId, it.chosenOptionId, it.elapsedMs) },
)

/**
 * The score shown for a session. The local-immediate score is **provisional** until
 * the server re-scores the submission and returns the **authoritative** value
 * (MCG-11), which reconciles/overrides it for the leaderboard. The actual network
 * submit/read is MCG-11; this models the states + the transition.
 */
sealed interface SessionScore {
    /** The number to show the player right now. */
    val display: Int
    val isConfirmed: Boolean

    /** Local-immediate score, shown straight after play; not yet server-confirmed. */
    data class Provisional(val local: Int) : SessionScore {
        override val display: Int get() = local
        override val isConfirmed: Boolean get() = false

        /** Reconcile with the server's authoritative re-score. */
        fun confirm(authoritative: Int): Confirmed = Confirmed(local = local, authoritative = authoritative)
    }

    /** Server-authoritative score — what the leaderboard uses. */
    data class Confirmed(val local: Int, val authoritative: Int) : SessionScore {
        override val display: Int get() = authoritative
        override val isConfirmed: Boolean get() = true
    }
}
