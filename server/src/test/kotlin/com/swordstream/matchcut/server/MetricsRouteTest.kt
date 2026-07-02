package com.swordstream.matchcut.server

import com.swordstream.matchcut.server.metrics.Cohorts
import com.swordstream.matchcut.server.metrics.Funnel
import com.swordstream.matchcut.server.metrics.MetricsReader
import com.swordstream.matchcut.server.metrics.MetricsReport
import com.swordstream.matchcut.server.metrics.RetentionStep
import com.swordstream.matchcut.server.metrics.Totals
import com.swordstream.matchcut.server.metrics.WeekMetrics
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/** /admin/metrics route (MCG-183) with a fake reader — no DB. SQL lives in MetricsRepositoryDbTest. */
class MetricsRouteTest {

    private val report = MetricsReport(
        generatedAt = "2026-06-26T00:00:00Z",
        totals = Totals(registeredPlayers = 10, everPlayed = 7, namedPlayers = 3),
        funnel = Funnel(registered = 10, everPlayed = 7, named = 3, paid = null),
        weeks = listOf(
            WeekMetrics("w1", 1, "Week one", "2026-06-01T00:00:00Z", "2026-06-08T00:00:00Z", activePlayers = 5, avgScore = 2.4),
        ),
        retention = listOf(
            RetentionStep("w1", "Week one", "w2", base = 5, retained = 2, retentionPct = 40.0),
        ),
        cohorts = Cohorts(latestPackId = "w1", newActive = 2, returningActive = 3),
    )
    private val reader = MetricsReader { report }

    @Test
    fun route_absent_when_admin_disabled() = testApplication {
        application { module(metrics = reader, adminToken = null) }
        // No ADMIN_TOKEN → the route is never installed, so it's a 404, not a 401.
        assertEquals(HttpStatusCode.NotFound, client.get("/admin/metrics").status)
    }

    @Test
    fun requires_the_admin_token() = testApplication {
        application { module(metrics = reader, adminToken = "s3cret") }
        assertEquals(HttpStatusCode.Unauthorized, client.get("/admin/metrics").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/admin/metrics") { bearerAuth("wrong") }.status)
    }

    @Test
    fun returns_the_report_with_the_token() = testApplication {
        application { module(metrics = reader, adminToken = "s3cret") }
        val client = createClient { install(ContentNegotiation) { json() } }
        val resp = client.get("/admin/metrics") { bearerAuth("s3cret") }
        assertEquals(HttpStatusCode.OK, resp.status)
        assertEquals(report, resp.body<MetricsReport>())
    }
}
