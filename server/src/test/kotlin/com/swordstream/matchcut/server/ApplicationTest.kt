package com.swordstream.matchcut.server

import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScorePrincipal
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Skeleton-level tests for the service wiring (MCG-54): no DB needed — readiness
 * and the auth verifier are injected.
 */
class ApplicationTest {

    @Test
    fun health_isAlwaysOk() = testApplication {
        application { module() }
        val resp = client.get("/health")
        assertEquals(HttpStatusCode.OK, resp.status)
        assertEquals("ok", resp.bodyAsText())
    }

    @Test
    fun ready_returns200_whenDependenciesUp() = testApplication {
        application { module(readiness = ReadinessCheck { true }) }
        assertEquals(HttpStatusCode.OK, client.get("/ready").status)
    }

    @Test
    fun ready_returns503_whenDbUnavailable() = testApplication {
        application { module(readiness = ReadinessCheck { false }) }
        assertEquals(HttpStatusCode.ServiceUnavailable, client.get("/ready").status)
    }

    @Test
    fun scores_rejectsUnauthenticated_with401() = testApplication {
        // Default seam rejects everything.
        application { module() }
        assertEquals(HttpStatusCode.Unauthorized, client.post("/scores").status)
    }

    @Test
    fun scores_authenticatedReachesStub_501() = testApplication {
        val verifier = ScoreAuthVerifier { token ->
            if (token == "good-token") ScorePrincipal("player-1") else null
        }
        application { module(verifier = verifier) }

        // Bad token → still 401.
        assertEquals(
            HttpStatusCode.Unauthorized,
            client.post("/scores") { bearerAuth("nope") }.status,
        )
        // Good token passes the seam and hits the MCG-11 stub.
        assertEquals(
            HttpStatusCode.NotImplemented,
            client.post("/scores") { bearerAuth("good-token") }.status,
        )
    }
}
