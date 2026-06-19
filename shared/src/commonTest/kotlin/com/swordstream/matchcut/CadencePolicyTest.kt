package com.swordstream.matchcut

import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.cadence.WindowState
import com.swordstream.matchcut.data.LeaderboardWindow
import com.swordstream.matchcut.data.PackManifestEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CadencePolicyTest {

    private fun entry(id: String, release: String, opens: String, closes: String) = PackManifestEntry(
        id = id, packVersion = 1, schemaVersion = "1.0.0", releaseDate = release,
        leaderboard = LeaderboardWindow(opens, closes), file = "$id-1.sqlite", size = 100, sha256 = "x",
    )

    private val w23 = entry("noir", "2026-06-05", "2026-06-05", "2026-06-12")
    private val w24 = entry("heist", "2026-06-12", "2026-06-12", "2026-06-19")
    private val all = listOf(w23, w24)

    @Test
    fun current_pack_picks_latest_release_on_or_before_today() {
        assertNull(CadencePolicy.currentPack(all, "2026-06-04"))           // before first release
        assertEquals("noir", CadencePolicy.currentPack(all, "2026-06-05")?.id)  // release day (boundary)
        assertEquals("noir", CadencePolicy.currentPack(all, "2026-06-10")?.id)  // mid-week
        assertEquals("heist", CadencePolicy.currentPack(all, "2026-06-12")?.id) // next release day
        assertEquals("heist", CadencePolicy.currentPack(all, "2026-06-30")?.id) // latest stays active
    }

    @Test
    fun window_state_boundaries_are_inclusive() {
        assertEquals(WindowState.Upcoming, CadencePolicy.windowState(w23, "2026-06-04"))
        assertTrue(CadencePolicy.windowState(w23, "2026-06-05") is WindowState.Open) // opens day
        assertTrue(CadencePolicy.windowState(w23, "2026-06-12") is WindowState.Open) // closes day inclusive
        assertEquals("2026-06-12", (CadencePolicy.windowState(w23, "2026-06-08") as WindowState.Open).closesIso)
        assertEquals(WindowState.Closed, CadencePolicy.windowState(w23, "2026-06-13"))
    }

    @Test
    fun days_until_handles_direction_and_leap_years() {
        assertEquals(4, CadencePolicy.daysUntil("2026-06-08", "2026-06-12"))
        assertEquals(-4, CadencePolicy.daysUntil("2026-06-12", "2026-06-08"))
        assertEquals(0, CadencePolicy.daysUntil("2026-06-08", "2026-06-08"))
        assertEquals(1, CadencePolicy.daysUntil("2026-02-28", "2026-03-01")) // 2026 not leap
        assertEquals(2, CadencePolicy.daysUntil("2024-02-28", "2024-03-01")) // 2024 leap
    }

    @Test
    fun weekly_streak_counts_consecutive_iso_weeks() {
        // First ever play (no stored date) starts the run at 1.
        assertEquals(1, CadencePolicy.weeklyStreak(lastPlayedIso = null, todayIso = "2026-06-08", previousStreak = 0))

        // Mondays of consecutive ISO weeks → +1.
        assertEquals(3, CadencePolicy.weeklyStreak("2026-06-01", "2026-06-08", previousStreak = 2))
        // Cross-week even when days span < 7 (Sun → next Mon is the next ISO week).
        assertEquals(2, CadencePolicy.weeklyStreak("2026-06-07", "2026-06-08", previousStreak = 1))

        // Same ISO week (a re-open) doesn't extend the streak.
        assertEquals(2, CadencePolicy.weeklyStreak("2026-06-08", "2026-06-12", previousStreak = 2)) // Mon→Fri, same week
        // Skipping a week resets to 1.
        assertEquals(1, CadencePolicy.weeklyStreak("2026-06-01", "2026-06-15", previousStreak = 5))

        // Legacy 0 from the old in-session value is treated as a real streak of 1.
        assertEquals(2, CadencePolicy.weeklyStreak("2026-06-01", "2026-06-08", previousStreak = 0))
    }
}
