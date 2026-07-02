package com.swordstream.matchcut.server.metrics

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pure render of the admin dashboard HTML (MCG-184) — no server. Route wiring is in DashboardRouteTest. */
class DashboardTest {

    private fun report(
        weeks: List<WeekMetrics> = listOf(
            WeekMetrics("noir_w1", 1, "Week one", "2026-06-01T00:00:00Z", "2026-06-08T00:00:00Z", activePlayers = 5, avgScore = 2.44),
            WeekMetrics("noir_w2", 2, "Week two", "2026-06-08T00:00:00Z", "2026-06-15T00:00:00Z", activePlayers = 8, avgScore = 3.1),
        ),
        retention: List<RetentionStep> = listOf(
            RetentionStep("noir_w1", "Week one", "noir_w2", base = 5, retained = 2, retentionPct = 40.0),
        ),
        cohorts: Cohorts = Cohorts(latestPackId = "noir_w2", newActive = 3, returningActive = 5),
    ) = MetricsReport(
        generatedAt = "2026-06-26T00:00:00Z",
        totals = Totals(registeredPlayers = 10, everPlayed = 7, namedPlayers = 3),
        funnel = Funnel(registered = 10, everPlayed = 7, named = 3, paid = null),
        weeks = weeks,
        retention = retention,
        cohorts = cohorts,
    )

    @Test
    fun renders_totals_weeks_and_retention() {
        val html = renderMetricsDashboard(report())
        assertTrue(html.startsWith("<!DOCTYPE html>"), "should be a full HTML document")
        // Totals
        assertContains(html, ">10<")   // registered
        assertContains(html, ">7<")    // ever played
        // Weekly rows: WAP, avg score to 1dp, short date
        assertContains(html, ">5<")
        assertContains(html, "2.4")     // 2.44 → 2.4
        assertContains(html, "2026-06-01")
        assertFalse(html.contains("2026-06-01T00:00:00Z"), "dates should be shortened, not raw ISO")
        // Retention pct
        assertContains(html, "40.0%")
        // Sparkline drawn (two points)
        assertContains(html, "<polyline")
        // Funnel section with its stages and the blocked paid seam
        assertContains(html, "Conversion funnel")
        assertContains(html, "Ever played")
        assertContains(html, "blocked — awaiting a paid tier")
        // New-vs-returning cohorts for the latest week
        assertContains(html, "New vs returning")
        assertContains(html, "noir_w2")   // latest pack id
        assertContains(html, "Returning")
    }

    @Test
    fun shows_paid_stage_when_present() {
        val html = renderMetricsDashboard(
            report().copy(funnel = Funnel(registered = 10, everPlayed = 7, named = 3, paid = 2))
        )
        assertFalse(html.contains("blocked — awaiting a paid tier"), "paid stage should render as a real row once present")
    }

    @Test
    fun cohorts_empty_when_no_latest_activity() {
        val html = renderMetricsDashboard(
            report(weeks = emptyList(), retention = emptyList())
                .copy(cohorts = Cohorts(latestPackId = null, newActive = 0, returningActive = 0))
        )
        assertContains(html, "No activity in the latest week yet.")
    }

    @Test
    fun escapes_html_in_titles() {
        val html = renderMetricsDashboard(
            report(
                weeks = listOf(
                    WeekMetrics("w1", 1, "<script>alert(1)</script>", "2026-06-01T00:00:00Z", "2026-06-08T00:00:00Z", 1, 0.0),
                    WeekMetrics("w2", 1, "safe", "2026-06-08T00:00:00Z", "2026-06-15T00:00:00Z", 1, 0.0),
                ),
                retention = emptyList(),
            )
        )
        assertFalse(html.contains("<script>alert(1)</script>"), "raw title markup must not survive")
        assertContains(html, "&lt;script&gt;alert(1)&lt;/script&gt;")
    }

    @Test
    fun handles_empty_report() {
        val html = renderMetricsDashboard(report(weeks = emptyList(), retention = emptyList()))
        assertContains(html, "No weekly packs yet.")
        assertContains(html, "Needs at least two consecutive weeks.")
        assertFalse(html.contains("<polyline"), "no sparkline without a series")
    }

    @Test
    fun omits_sparkline_for_a_single_week() {
        val html = renderMetricsDashboard(
            report(
                weeks = listOf(WeekMetrics("w1", 1, "Only", "2026-06-01T00:00:00Z", "2026-06-08T00:00:00Z", 4, 1.0)),
                retention = emptyList(),
            )
        )
        assertFalse(html.contains("<polyline"), "a single point has no line")
    }
}
