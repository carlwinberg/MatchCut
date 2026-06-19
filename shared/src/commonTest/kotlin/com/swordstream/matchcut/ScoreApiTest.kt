package com.swordstream.matchcut

import com.swordstream.matchcut.data.AppJson
import com.swordstream.matchcut.data.NameLookup
import com.swordstream.matchcut.data.NameUpdate
import com.swordstream.matchcut.data.ScoreApiClient
import com.swordstream.matchcut.data.ScoreSync
import com.swordstream.matchcut.data.TokenProvider
import com.swordstream.matchcut.engine.AnswerResult
import com.swordstream.matchcut.engine.SessionResult
import com.swordstream.matchcut.engine.toSubmission
import com.swordstream.matchcut.protocol.LeaderboardEntry
import com.swordstream.matchcut.protocol.LeaderboardPage
import com.swordstream.matchcut.protocol.ScoreResult
import com.swordstream.matchcut.ui.ApiLeaderboardSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val withToken = TokenProvider { "tok-123" }
private val noToken = TokenProvider { null }

private fun mockClient(tokens: TokenProvider, respond: (path: String) -> Pair<String, HttpStatusCode>): ScoreApiClient {
    val engine = MockEngine { request ->
        val (text, status) = respond(request.url.encodedPath)
        respond(text, status, headersOf(HttpHeaders.ContentType, "application/json"))
    }
    return ScoreApiClient(HttpClient(engine), "https://api.test/", tokens)
}

class ScoreApiClientTest {

    @Test
    fun submit_returns_server_result_on_200() = runTest {
        val result = ScoreResult("p", 1, score = 2, total = 3, rank = 5)
        val api = mockClient(withToken) { AppJson.encodeToString(ScoreResult.serializer(), result) to HttpStatusCode.OK }
        assertEquals(result, api.submit(submission()))
    }

    @Test
    fun submit_is_null_without_a_token() = runTest {
        val api = mockClient(noToken) { "" to HttpStatusCode.OK }
        assertNull(api.submit(submission()))
    }

    @Test
    fun submit_is_null_on_non_2xx() = runTest {
        val api = mockClient(withToken) { "nope" to HttpStatusCode.InternalServerError }
        assertNull(api.submit(submission()))
    }

    @Test
    fun leaderboard_returns_page_on_200() = runTest {
        val page = LeaderboardPage("p", 1, listOf(LeaderboardEntry(1, "ace", 3)), you = LeaderboardEntry(1, "ace", 3))
        val api = mockClient(withToken) { AppJson.encodeToString(LeaderboardPage.serializer(), page) to HttpStatusCode.OK }
        assertEquals(page, api.leaderboard("p", 1))
    }

    @Test
    fun leaderboard_is_null_without_a_token() = runTest {
        val api = mockClient(noToken) { "" to HttpStatusCode.OK }
        assertNull(api.leaderboard("p", 1))
    }

    private fun submission() =
        SessionResult("s", "p", 1, localScore = 2, total = 3, bestStreak = 1, answers = emptyList()).toSubmission()
}

/**
 * MCG-83: a throwable escaping the engine must degrade to the best-effort fallback, never
 * propagate. (The Android dispatcher-thread crash-guard is wired in Network.android.kt;
 * here we lock in that the in-coroutine catch covers a thrown engine for every call.)
 */
class ScoreApiClientResilienceTest {

    private fun throwingClient(): ScoreApiClient {
        val engine = MockEngine { throw RuntimeException("engine blew up") }
        return ScoreApiClient(HttpClient(engine), "https://api.test/", withToken)
    }

    @Test
    fun every_best_effort_call_degrades_when_the_engine_throws() = runTest {
        val api = throwingClient()
        val submission = SessionResult("s", "p", 1, localScore = 2, total = 3, bestStreak = 1, answers = emptyList()).toSubmission()
        assertEquals(false, api.register())
        assertNull(api.submit(submission))
        assertNull(api.leaderboard("p", 1))
        assertEquals(NameLookup.Unavailable, api.myName())
        assertEquals(NameUpdate.Unavailable, api.setName("Noir Hound"))
    }
}

class ScoreSyncTest {

    @Test
    fun reconciles_provisional_to_server_authoritative() = runTest {
        val server = ScoreResult("p", 1, score = 3, total = 3, rank = 1)
        val api = mockClient(withToken) { AppJson.encodeToString(ScoreResult.serializer(), server) to HttpStatusCode.OK }
        val score = ScoreSync(api).submitAndReconcile(result(local = 2))
        assertTrue(score.isConfirmed)
        assertEquals(3, score.display) // server value wins
    }

    @Test
    fun stays_provisional_when_submit_fails() = runTest {
        val api = mockClient(noToken) { "" to HttpStatusCode.OK } // no token → null
        val score = ScoreSync(api).submitAndReconcile(result(local = 2))
        assertEquals(false, score.isConfirmed)
        assertEquals(2, score.display) // local kept
    }

    private fun result(local: Int) = SessionResult(
        sessionId = "s", packId = "p", packVersion = 1,
        localScore = local, total = 3, bestStreak = 0,
        answers = listOf(AnswerResult("q1", "a", true, "a", 1000)),
    )
}

class ApiLeaderboardSourceTest {

    @Test
    fun maps_page_to_rows_and_marks_you() = runTest {
        val page = LeaderboardPage(
            "p", 1,
            top = listOf(LeaderboardEntry(1, "ace", 3), LeaderboardEntry(2, "me", 2)),
            you = LeaderboardEntry(2, "me", 2),
        )
        val api = mockClient(withToken) { AppJson.encodeToString(LeaderboardPage.serializer(), page) to HttpStatusCode.OK }
        val rows = ApiLeaderboardSource(api, "p", 1).standings("me", 2)
        assertEquals(listOf("ace", "me"), rows.map { it.handle })
        assertEquals(listOf(false, true), rows.map { it.isYou })
    }

    @Test
    fun appends_you_when_outside_top_n() = runTest {
        val page = LeaderboardPage(
            "p", 1,
            top = listOf(LeaderboardEntry(1, "ace", 3)),
            you = LeaderboardEntry(42, "me", 1),
        )
        val api = mockClient(withToken) { AppJson.encodeToString(LeaderboardPage.serializer(), page) to HttpStatusCode.OK }
        val rows = ApiLeaderboardSource(api, "p", 1).standings("me", 1)
        assertEquals(2, rows.size)
        assertEquals(42, rows.last().rank)
        assertTrue(rows.last().isYou)
    }

    @Test
    fun empty_board_on_failure() = runTest {
        val api = mockClient(noToken) { "" to HttpStatusCode.OK }
        assertTrue(ApiLeaderboardSource(api, "p", 1).standings("me", 1).isEmpty())
    }
}
