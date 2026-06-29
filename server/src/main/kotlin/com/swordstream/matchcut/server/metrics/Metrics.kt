package com.swordstream.matchcut.server.metrics

import kotlinx.serialization.Serializable

/**
 * Privacy-clean engagement metrics derived from the score backend's existing tables
 * (MCG-183, epic MCG-182). Everything here is an aggregate count over `submission` /
 * `identity` / `pack` — no per-user export, no PII, no third-party tracking. This is
 * the "middle of the funnel" the Play Console can't see (who actually plays weekly,
 * and whether they come back).
 */
@Serializable
data class MetricsReport(
    val generatedAt: String,
    val totals: Totals,
    val weeks: List<WeekMetrics>,
    val retention: List<RetentionStep>,
)

/** Lifetime aggregates across all weeks. */
@Serializable
data class Totals(
    /** Rows in `identity` — devices that registered a play key. */
    val registeredPlayers: Int,
    /** Distinct handles that have ever submitted a run. */
    val everPlayed: Int,
    /** Identities that have set a display name — an engagement leading indicator. */
    val namedPlayers: Int,
)

/** One weekly pack's engagement. [activePlayers] is the true weekly-active count (WAP). */
@Serializable
data class WeekMetrics(
    val packId: String,
    val packVersion: Int,
    val title: String?,
    val opensAt: String,
    val closesAt: String,
    val activePlayers: Int,
    val avgScore: Double,
)

/**
 * Week-over-week retention between two consecutive packs (ordered by `opens_at`):
 * [retained] of the [base] players who submitted [fromPackId] also submitted
 * [toPackId]. [retentionPct] is retained/base × 100 (0 when base is 0).
 */
@Serializable
data class RetentionStep(
    val fromPackId: String,
    val fromTitle: String?,
    val toPackId: String,
    val base: Int,
    val retained: Int,
    val retentionPct: Double,
)

/**
 * Source of the engagement report. Injected into the route so it can be tested
 * without a database (the real implementation is [com.swordstream.matchcut.server.db.MetricsRepository]).
 */
fun interface MetricsReader {
    fun report(): MetricsReport
}
