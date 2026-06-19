package com.swordstream.matchcut.server.pack

import java.time.Instant

/**
 * The re-scorer's view of a built pack (MCG-57): the answer key + the authored
 * leaderboard window. Immutable per (packId, packVersion) — safe to cache.
 *
 * Window semantics: the authored dates are whole days (UTC), both inclusive and
 * playable. `opensAt` is the start of the opens day; `closesAt` is the start of the day
 * *after* the closes day — so the half-open window `[opensAt, closesAt)` covers the opens
 * day through the **end of the closes day** (MCG-88: the client offers play all of the
 * closing day, so the server must accept it). The submission endpoint (MCG-58) accepts a
 * run iff `opensAt <= now < closesAt`.
 */
data class PackKey(
    val packId: String,
    val packVersion: Int,
    val title: String,
    /** questionId -> the id of the one correct option. */
    val correctOptionByQuestion: Map<String, String>,
    val opensAt: Instant,
    val closesAt: Instant,
) {
    val questionCount: Int get() = correctOptionByQuestion.size

    /** Re-score a run against the key: one point per answer that hit the correct option. */
    fun score(answers: List<Pair<String, String>>): Int =
        answers.count { (questionId, chosenOptionId) ->
            correctOptionByQuestion[questionId] == chosenOptionId
        }

    /** True iff [now] is within the authored open/close window. */
    fun isOpenAt(now: Instant): Boolean = !now.isBefore(opensAt) && now.isBefore(closesAt)
}
