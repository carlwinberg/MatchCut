package com.swordstream.matchcut.server

import com.swordstream.matchcut.protocol.LeaderboardEntry
import com.swordstream.matchcut.protocol.LeaderboardPage
import com.swordstream.matchcut.server.auth.ScoreAuthVerifier
import com.swordstream.matchcut.server.auth.ScorePrincipal
import com.swordstream.matchcut.server.scoring.LeaderboardReader
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/** /leaderboard route (MCG-59) with a fake reader — no DB. Repo logic is in LeaderboardRepositoryDbTest. */
class LeaderboardRouteTest {

    private val verifier = ScoreAuthVerifier { t -> if (t == "good-token") ScorePrincipal("player-1") else null }
    private val page = LeaderboardPage(
        packId = "noir_shadows_2026-w23",
        packVersion = 1,
        top = listOf(LeaderboardEntry(1, "noirhound", 3), LeaderboardEntry(2, "player-1", 2)),
        you = LeaderboardEntry(2, "player-1", 2),
    )

    @Test
    fun unauthenticated_is_401() = testApplication {
        application { module(verifier = verifier, leaderboard = LeaderboardReader { _, _, _, _ -> page }) }
        assertEquals(HttpStatusCode.Unauthorized, client.get("/leaderboard?pack=x&version=1").status)
    }

    @Test
    fun returns_the_page_for_pack_and_version() = testApplication {
        application {
            module(
                verifier = verifier,
                leaderboard = LeaderboardReader { packId, version, handle, limit ->
                    // The handle comes from the principal, not the query string.
                    assertEquals("player-1", handle)
                    assertEquals("noir_shadows_2026-w23", packId)
                    assertEquals(1, version)
                    assertEquals(20, limit) // default
                    page
                },
            )
        }
        val client = createClient { install(ContentNegotiation) { json() } }
        val resp = client.get("/leaderboard?pack=noir_shadows_2026-w23&version=1") { bearerAuth("good-token") }
        assertEquals(HttpStatusCode.OK, resp.status)
        assertEquals(page, resp.body<LeaderboardPage>())
    }

    @Test
    fun missing_params_is_400() = testApplication {
        application { module(verifier = verifier, leaderboard = LeaderboardReader { _, _, _, _ -> page }) }
        assertEquals(HttpStatusCode.BadRequest, client.get("/leaderboard") { bearerAuth("good-token") }.status)
        assertEquals(HttpStatusCode.BadRequest, client.get("/leaderboard?pack=x") { bearerAuth("good-token") }.status)
    }
}
