package com.swordstream.matchcut.cadence

import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.db.MatchCutDb

/** Whether this week's pack can still be played. */
sealed interface PlayState {
    /** No pack has been released yet (today predates every release). */
    data object NoPackYet : PlayState

    /** This week's pack is available and not yet completed. */
    data class Playable(val pack: PackManifestEntry) : PlayState

    /** This week's pack has been played — locked until the next drop. */
    data class AlreadyPlayed(val pack: PackManifestEntry, val localScore: Int) : PlayState
}

/**
 * The once-a-week gate (MCG-45): one ranked run per weekly pack. Derives the play
 * state from the current pack (MCG-44) and the local store (a completed session
 * for that pack id + version, MCG-36). A new packVersion re-opens play.
 */
class PlayGate(private val db: MatchCutDb) {
    fun stateFor(current: PackManifestEntry?): PlayState {
        if (current == null) return PlayState.NoPackYet
        val completed = db.matchCutQueries
            .completedSessionForPack(current.id, current.packVersion.toLong())
            .executeAsOneOrNull()
        val score = completed?.local_score
        return if (score != null) PlayState.AlreadyPlayed(current, score.toInt())
        else PlayState.Playable(current)
    }
}
