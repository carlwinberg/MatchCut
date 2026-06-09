package com.swordstream.matchcut.server

import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScorePrincipal
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/** Rate limiting on the API (MCG-78) — per-handle and the global ceiling. */
class RateLimitTest {

    // Each "good-*" token authenticates as its own handle (so the global vs per-handle
    // limiters can be told apart); anything else is rejected.
    private val verifier = ScoreAuthVerifier { token ->
        if (token != null && token.startsWith("good-")) ScorePrincipal(handle = token, publicKey = byteArrayOf(1)) else null
    }

    @Test
    fun a_single_handle_is_throttled_after_its_limit() = testApplication {
        application {
            module(verifier = verifier, rateLimits = RateLimits(perHandlePerMinute = 2))
        }
        // The same authenticated device: first two pass, the third is throttled.
        repeat(2) { assertEquals(HttpStatusCode.NoContent, client.post("/identity") { bearerAuth("good-x") }.status) }
        assertEquals(HttpStatusCode.TooManyRequests, client.post("/identity") { bearerAuth("good-x") }.status)
    }

    @Test
    fun the_global_ceiling_throttles_across_distinct_handles() = testApplication {
        application {
            // Tight global ceiling, generous per-handle: only the aggregate limiter bites.
            module(verifier = verifier, rateLimits = RateLimits(apiPerMinute = 2, perHandlePerMinute = 1_000))
        }
        // Three DIFFERENT devices — per-handle would let them all through, but the
        // global ceiling (2) throttles the third regardless of identity rotation.
        assertEquals(HttpStatusCode.NoContent, client.post("/identity") { bearerAuth("good-a") }.status)
        assertEquals(HttpStatusCode.NoContent, client.post("/identity") { bearerAuth("good-b") }.status)
        assertEquals(HttpStatusCode.TooManyRequests, client.post("/identity") { bearerAuth("good-c") }.status)
    }

    @Test
    fun health_is_never_rate_limited() = testApplication {
        application {
            module(verifier = verifier, rateLimits = RateLimits(apiPerMinute = 1))
        }
        // Even with the global ceiling at 1, /health stays outside all limiters.
        repeat(5) { assertEquals(HttpStatusCode.OK, client.get("/health").status) }
    }
}
