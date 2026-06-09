package com.swordstream.matchcut.server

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
}
