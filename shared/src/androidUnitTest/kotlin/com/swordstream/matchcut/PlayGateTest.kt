package com.swordstream.matchcut

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.swordstream.matchcut.cadence.PlayGate
import com.swordstream.matchcut.cadence.PlayState
import com.swordstream.matchcut.data.LeaderboardWindow
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.db.MatchCutDb
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlayGateTest {

    private fun freshDb(): MatchCutDb {
        val d = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MatchCutDb.Schema.create(d)
        return MatchCutDb(d)
    }

    private fun entry(id: String, version: Int) = PackManifestEntry(
        id = id, packVersion = version, schemaVersion = "1.0.0", releaseDate = "2026-06-05",
        leaderboard = LeaderboardWindow("2026-06-05", "2026-06-12"), file = "$id-$version.sqlite",
        size = 100, sha256 = "x",
    )

    @Test
    fun gate_opens_until_the_pack_is_completed() {
        val db = freshDb()
        val gate = PlayGate(db)
        val noir = entry("noir", 1)

        assertEquals(PlayState.NoPackYet, gate.stateFor(null))
        assertTrue(gate.stateFor(noir) is PlayState.Playable)

        // An in-progress (not completed) session does NOT lock the gate.
        db.matchCutQueries.insertSession("s0", "noir", 1L, 500L, null, null, "in_progress")
        assertTrue(gate.stateFor(noir) is PlayState.Playable)

        // Completing a session for this pack locks it.
        db.matchCutQueries.insertSession("s1", "noir", 1L, 1000L, null, null, "in_progress")
        db.matchCutQueries.completeSession(2000L, 2L, "s1")
        val state = gate.stateFor(noir)
        assertTrue(state is PlayState.AlreadyPlayed)
        assertEquals(2, (state as PlayState.AlreadyPlayed).localScore)

        // A new packVersion re-opens play.
        assertTrue(gate.stateFor(entry("noir", 2)) is PlayState.Playable)
    }
}
