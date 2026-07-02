package com.swordstream.matchcut.server

import com.swordstream.matchcut.server.metrics.Cohorts
import com.swordstream.matchcut.server.metrics.Funnel
import com.swordstream.matchcut.server.metrics.MetricsReader
import com.swordstream.matchcut.server.metrics.MetricsReport
import com.swordstream.matchcut.server.metrics.RetentionStep
import com.swordstream.matchcut.server.metrics.Totals
import com.swordstream.matchcut.server.metrics.WeekMetrics
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** /admin/dashboard HTML view (MCG-184) with a fake reader — no DB. */
class DashboardRouteTest {

    private val report = MetricsReport(
        generatedAt = "2026-06-26T00:00:00Z",
        totals = Totals(registeredPlayers = 10, everPlayed = 7, namedPlayers = 3),
        funnel = Funnel(registered = 10, everPlayed = 7, named = 3, paid = null),
        weeks = listOf(
            WeekMetrics("w1", 1, "Week one", "2026-06-01T00:00:00Z", "2026-06-08T00:00:00Z", activePlayers = 5, avgScore = 2.4),
        ),
        retention = listOf(RetentionStep("w1", "Week one", "w2", base = 5, retained = 2, retentionPct = 40.0)),
        cohorts = Cohorts(latestPackId = "w1", newActive = 2, returningActive = 3),
    )
    private val reader = MetricsReader { report }

    private fun basic(user: String, password: String): String =
        "Basic " + Base64.getEncoder().encodeToString("$user:$password".toByteArray())

    @Test
    fun route_absent_when_admin_disabled() = testApplication {
        application { module(metrics = reader, adminToken = null) }
        assertEquals(HttpStatusCode.NotFound, client.get("/admin/dashboard").status)
    }

    @Test
    fun requires_basic_credentials() = testApplication {
        application { module(metrics = reader, adminToken = "s3cret") }
        assertEquals(HttpStatusCode.Unauthorized, client.get("/admin/dashboard").status)
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.get("/admin/dashboard") { header(HttpHeaders.Authorization, basic("admin", "wrong")) }.status,
        )
    }

    @Test
    fun renders_html_with_the_token_as_password() = testApplication {
        application { module(metrics = reader, adminToken = "s3cret") }
        // Any username; the password must be the admin token.
        val resp = client.get("/admin/dashboard") { header(HttpHeaders.Authorization, basic("ignored", "s3cret")) }
        assertEquals(HttpStatusCode.OK, resp.status)
        assertEquals(ContentType.Text.Html, resp.contentType()?.withoutParameters())
        val html = resp.bodyAsText()
        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("40.0%"), "retention should render")
    }
}
