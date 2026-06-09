package com.swordstream.matchcut.engine

import com.swordstream.matchcut.protocol.AnswerSubmission
import com.swordstream.matchcut.protocol.ScoreSubmission

// The wire DTOs (AnswerSubmission, ScoreSubmission) now live in the shared
// :protocol module (MCG-56) so the client and server share one definition. The
// client-side score-state model (SessionScore) and the session→submission mapping
// stay here, since they depend on the engine's SessionResult.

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
