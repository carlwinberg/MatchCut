package com.swordstream.matchcut.server.auth

/** The authenticated player behind a request — a pseudonymous handle. */
data class ScorePrincipal(val handle: String)

/**
 * The auth seam for the score routes (MCG-54). A pluggable verifier: **MCG-10
 * supplies the real pseudonymous-identity implementation**. Until then the default
 * [RejectingScoreAuthVerifier] rejects everything, so the seam is closed and no
 * score route is ever accidentally left open.
 */
fun interface ScoreAuthVerifier {
    /** @return the principal for a valid credential, or null to reject (401). */
    fun verify(token: String?): ScorePrincipal?
}

/** Default seam state: reject all. Real identity arrives in MCG-10. */
val RejectingScoreAuthVerifier = ScoreAuthVerifier { null }
