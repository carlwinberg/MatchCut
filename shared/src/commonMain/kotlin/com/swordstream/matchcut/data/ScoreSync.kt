package com.swordstream.matchcut.data

import com.swordstream.matchcut.engine.SessionResult
import com.swordstream.matchcut.engine.SessionScore
import com.swordstream.matchcut.engine.toSubmission

/**
 * Submits a finished run and reconciles the provisional local score with the
 * server's authoritative re-score (MCG-61). On any network failure the score stays
 * Provisional — the player keeps their local-immediate score and offline reveal.
 */
class ScoreSync(private val client: ScoreApiClient) {

    suspend fun submitAndReconcile(result: SessionResult): SessionScore {
        val provisional = SessionScore.Provisional(result.localScore)
        val server = client.submit(result.toSubmission()) ?: return provisional
        return provisional.confirm(server.score)
    }
}
