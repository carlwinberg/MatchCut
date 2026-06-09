package com.swordstream.matchcut.server

import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScorePrincipal
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** POST /identity registration route (MCG-64) with a fake verifier — no DB. */
class IdentityRouteTest {

    private val publicKey = byteArrayOf(1, 2, 3, 4, 5)
    private val verifier = ScoreAuthVerifier { token ->
        if (token == "good-token") ScorePrincipal(handle = "mc-abc", publicKey = publicKey) else null
    }

    @Test
    fun unauthenticated_is_401() = testApplication {
        application { module(verifier = verifier) }
        assertEquals(HttpStatusCode.Unauthorized, client.post("/identity").status)
    }

    @Test
    fun registers_the_principal_and_returns_204() = testApplication {
        val recorded = mutableListOf<Pair<String, ByteArray>>()
        application {
            module(verifier = verifier, registrar = IdentityRegistrar { handle, pk -> recorded += handle to pk })
        }
        val resp = client.post("/identity") { bearerAuth("good-token") }
        assertEquals(HttpStatusCode.NoContent, resp.status)
        assertEquals(1, recorded.size)
        assertEquals("mc-abc", recorded[0].first)
        assertTrue(publicKey.contentEquals(recorded[0].second))
    }
}
