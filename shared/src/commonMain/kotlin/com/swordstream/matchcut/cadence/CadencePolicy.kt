package com.swordstream.matchcut.cadence

import com.swordstream.matchcut.data.PackManifestEntry

/** State of a pack's leaderboard window relative to a given day. */
sealed interface WindowState {
    /** Before the window opens. */
    data object Upcoming : WindowState

    /** Open; [closesIso] is the last day rankings count. */
    data class Open(val closesIso: String) : WindowState

    /** After the window closes. */
    data object Closed : WindowState
}

/**
 * Weekly cadence rules (MCG-44). Pure date logic over manifest entries — ISO
 * `YYYY-MM-DD` strings compare lexicographically == chronologically, so no clock
 * or date library is needed here. The platform supplies `today` (MCG-47).
 */
object CadencePolicy {

    /** The active pack for [todayIso]: the latest release on or before today (or null). */
    fun currentPack(entries: List<PackManifestEntry>, todayIso: String): PackManifestEntry? =
        entries.filter { it.releaseDate <= todayIso }.maxByOrNull { it.releaseDate }

    /** Where [todayIso] sits relative to the entry's leaderboard window. */
    fun windowState(entry: PackManifestEntry, todayIso: String): WindowState = when {
        todayIso < entry.leaderboard.opens -> WindowState.Upcoming
        todayIso > entry.leaderboard.closes -> WindowState.Closed
        else -> WindowState.Open(entry.leaderboard.closes)
    }

    /** Whole days from [fromIso] to [toIso] (negative if [toIso] is in the past). */
    fun daysUntil(fromIso: String, toIso: String): Int = (epochDay(toIso) - epochDay(fromIso)).toInt()

    /**
     * The weekly play streak after a run completed on [todayIso] (MCG-74). The cadence is
     * one pack per ISO week, so "in a row" means consecutive ISO weeks played:
     *  - no prior play → 1 (this week starts the run),
     *  - same ISO week as the last play → unchanged (a re-open doesn't extend it),
     *  - the very next ISO week → +1,
     *  - a gap of a week or more → reset to 1.
     * [previousStreak] is the stored streak; [lastPlayedIso] the stored last-played date
     * (null if never). Weeks are Monday-aligned so adjacent ISO weeks differ by exactly 1.
     */
    fun weeklyStreak(lastPlayedIso: String?, todayIso: String, previousStreak: Int): Int {
        if (lastPlayedIso == null) return 1
        val held = maxOf(previousStreak, 1) // guard against legacy 0s from the old in-session value
        return when (isoWeekIndex(todayIso) - isoWeekIndex(lastPlayedIso)) {
            0L -> held          // same week — already counted
            1L -> held + 1      // consecutive week
            else -> 1           // gap (or clock skew into the past) — restart
        }
    }

    /** Monday-aligned ISO-week index: adjacent weeks differ by 1. (Dates here are post-epoch.) */
    private fun isoWeekIndex(iso: String): Long = (epochDay(iso) + 3) / 7

    /** Days-from-civil (Howard Hinnant): `YYYY-MM-DD` → days since 1970-01-01. */
    private fun epochDay(iso: String): Long {
        val y = iso.substring(0, 4).toInt()
        val m = iso.substring(5, 7).toInt()
        val d = iso.substring(8, 10).toInt()
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val mp = if (m > 2) m - 3 else m + 9
        val doy = (153 * mp + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era.toLong() * 146097 + doe - 719468
    }
}
