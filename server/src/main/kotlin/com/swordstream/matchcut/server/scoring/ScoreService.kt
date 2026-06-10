package com.swordstream.matchcut.server.scoring

import com.swordstream.matchcut.protocol.ScoreResult
import com.swordstream.matchcut.protocol.ScoreSubmission
import java.time.Instant

/** Outcome of a score submission — the route maps each to an HTTP status. */
sealed interface ScoreOutcome {
    /** Re-scored and recorded; carries the authoritative result. */
    data class Scored(val result: ScoreResult) : ScoreOutcome

    /** The pack's open/close window is not currently open (server clock). */
    data object WindowClosed : ScoreOutcome

    /** No such pack/version is published. */
    data object UnknownPack : ScoreOutcome

    /**
     * The submission failed basic input validation (negative timing, duplicate or
     * unknown question ids) and was rejected before scoring or persisting (MCG-70).
     */
    data class Invalid(val reason: String) : ScoreOutcome
}

/**
 * The soft-board engine (MCG-58): re-score a submitted run against the pack key and
 * record it. [now] is injected so window logic is deterministic in tests.
 */
fun interface ScoreService {
    fun submit(handle: String, submission: ScoreSubmission, now: Instant): ScoreOutcome
}
