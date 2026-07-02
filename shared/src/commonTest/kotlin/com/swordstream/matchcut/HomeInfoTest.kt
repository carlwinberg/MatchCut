package com.swordstream.matchcut

import com.swordstream.matchcut.cadence.PlayState
import com.swordstream.matchcut.data.LeaderboardWindow
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.pack.Pack
import com.swordstream.matchcut.ui.homeInfoFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeInfoTest {

    private val entry = PackManifestEntry(
        id = "noir", packVersion = 1, schemaVersion = "1.0.0", releaseDate = "2026-06-05",
        leaderboard = LeaderboardWindow(opens = "2026-06-05", closes = "2026-06-12"),
        file = "noir-1.sqlite", size = 100, sha256 = "x",
    )
    private val entries = listOf(entry)
    private val pack = Pack(
        id = "noir", packVersion = 1, title = "Noir Shadows", theme = "film-noir",
        releaseDate = "2026-06-05", leaderboardOpens = "2026-06-05", leaderboardCloses = "2026-06-12",
        questions = emptyList(),
    )

    @Test
    fun open_window_and_unplayed_pack_can_be_played() {
        val info = homeInfoFor(pack, entries, todayIso = "2026-06-08", playState = PlayState.Playable(entry))
        assertTrue(info.isOpen)
        assertTrue(info.canPlay)
    }

    @Test
    fun closed_window_cannot_be_played_even_when_gate_is_playable() {
        // MCG-167: after the window closes but before the next release, currentPack still
        // returns the just-closed pack and PlayGate still says Playable. Home must not
        // offer a run that the server would reject with 409 WindowClosed.
        val info = homeInfoFor(pack, entries, todayIso = "2026-06-15", playState = PlayState.Playable(entry))
        assertFalse(info.isOpen)
        assertFalse(info.canPlay)
    }

    @Test
    fun already_played_score_surfaces_regardless_of_window() {
        val played = homeInfoFor(pack, entries, todayIso = "2026-06-08", playState = PlayState.AlreadyPlayed(entry, 7))
        assertEquals(7, played.alreadyPlayedScore)
        assertFalse(played.canPlay)
    }
}
