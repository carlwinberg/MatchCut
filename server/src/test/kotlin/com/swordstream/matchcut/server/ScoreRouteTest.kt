package com.swordstream.matchcut.server

import com.swordstream.matchcut.protocol.AnswerSubmission
import com.swordstream.matchcut.protocol.ScoreResult
import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScorePrincipal
import com.swordstream.matchcut.server.scoring.ScoreOutcome
import com.swordstream.matchcut.server.scoring.ScoreService
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * /scores route ↔ outcome mapping (MCG-58), with a FAKE ScoreService — no DB. The
 * re-scoring/persistence logic itself is covered by ScoreServiceDbTest.
 */
class ScoreRouteTest {

    private val verifier = ScoreAuthVerifier { token ->
        if (token == "good-token") ScorePrincipal("player-1") else null
    }
    private val submission = ScoreSubmission(
        packId = "noir_shadows_2026-w23",
        packVersion = 1,
        answers = listOf(AnswerSubmission("q1", "a", 1200)),
    )

    private fun outcomeService(outcome: ScoreOutcome) = ScoreService { _, _, _ -> outcome }

    @Test
    fun unauthenticated_is_401() = testApplication {
        application { module(verifier = verifier, score = outcomeService(ScoreOutcome.WindowClosed)) }
        assertEquals(HttpStatusCode.Unauthorized, client.post("/scores").status)
    }

    @Test
    fun scored_returns_200_with_authoritative_result() = testApplication {
        val result = ScoreResult("noir_shadows_2026-w23", 1, score = 1, total = 1, rank = 3)
        application { module(verifier = verifier, score = outcomeService(ScoreOutcome.Scored(result))) }
        val client = createClient { install(ContentNegotiation) { json() } }

        val resp = client.post("/scores") {
            bearerAuth("good-token")
            contentType(ContentType.Application.Json)
            setBody(submission)
        }
        assertEquals(HttpStatusCode.OK, resp.status)
        assertEquals(result, resp.body<ScoreResult>())
    }

    @Test
    fun window_closed_is_409() = testApplication {
        application { module(verifier = verifier, score = outcomeService(ScoreOutcome.WindowClosed)) }
        val client = createClient { install(ContentNegotiation) { json() } }
        val resp = client.post("/scores") {
            bearerAuth("good-token")
            contentType(ContentType.Application.Json)
            setBody(submission)
        }
        assertEquals(HttpStatusCode.Conflict, resp.status)
    }

    @Test
    fun unknown_pack_is_404() = testApplication {
        application { module(verifier = verifier, score = outcomeService(ScoreOutcome.UnknownPack)) }
        val client = createClient { install(ContentNegotiation) { json() } }
        val resp = client.post("/scores") {
            bearerAuth("good-token")
            contentType(ContentType.Application.Json)
            setBody(submission)
        }
        assertEquals(HttpStatusCode.NotFound, resp.status)
    }
}
