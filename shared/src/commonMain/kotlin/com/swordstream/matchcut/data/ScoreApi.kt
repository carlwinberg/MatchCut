package com.swordstream.matchcut.data

import com.swordstream.matchcut.protocol.LeaderboardPage
import com.swordstream.matchcut.protocol.NameError
import com.swordstream.matchcut.protocol.NameView
import com.swordstream.matchcut.protocol.ScoreResult
import com.swordstream.matchcut.protocol.ScoreSubmission
import com.swordstream.matchcut.protocol.SetNameRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess

/**
 * Supplies the bearer token for the authenticated score API. The real
 * pseudonymous-identity token arrives in MCG-10; until then this returns null and
 * the score features degrade gracefully (provisional score, empty board).
 */
fun interface TokenProvider {
    suspend fun token(): String?
}

/**
 * Build a [ScoreApiClient] with the platform Ktor client — keeps the Ktor engine
 * type out of consumers (e.g. androidApp), which only see :shared's public API.
 */
fun scoreApiClient(baseUrl: String, tokens: TokenProvider): ScoreApiClient =
    ScoreApiClient(createHttpClient(), baseUrl, tokens)

/**
 * Client for the authenticated score API (MCG-61). Networking is **best-effort**:
 * no token, offline, or a non-2xx response all return null — play and reveal are
 * fully offline and are never blocked; only submission/board degrade.
 *
 * JSON is handled with [AppJson] directly (matching PackManifestClient) so no
 * client-side content-negotiation plugin is needed.
 */
class ScoreApiClient(
    private val httpClient: HttpClient,
    baseUrl: String,
    private val tokens: TokenProvider,
) {
    private val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"

    /** Register the device pseudonym (POST /identity); best-effort, returns success. */
    suspend fun register(): Boolean {
        val token = tokens.token() ?: return false
        return try {
            httpClient.post("${base}identity") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }.status.isSuccess()
        } catch (_: Throwable) {
            false
        }
    }

    /** Submit answers + timing; returns the server's authoritative [ScoreResult], or null. */
    suspend fun submit(submission: ScoreSubmission): ScoreResult? {
        val token = tokens.token() ?: return null
        return try {
            val resp = httpClient.post("${base}scores") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(AppJson.encodeToString(ScoreSubmission.serializer(), submission))
            }
            if (resp.status.isSuccess()) {
                AppJson.decodeFromString(ScoreResult.serializer(), resp.bodyAsText())
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** Read the device's current leaderboard name (GET /identity/name, MCG-91). */
    suspend fun myName(): NameLookup {
        val token = tokens.token() ?: return NameLookup.Unavailable
        return try {
            val resp = httpClient.get("${base}identity/name") {
                header(HttpHeaders.Authorization, "Bearer $token")
            }
            if (resp.status.isSuccess()) {
                NameLookup.Known(AppJson.decodeFromString(NameView.serializer(), resp.bodyAsText()).displayName)
            } else {
                NameLookup.Unavailable
            }
        } catch (_: Throwable) {
            NameLookup.Unavailable
        }
    }

    /** Set/change the leaderboard name (PUT /identity/name, MCG-91). The server is the
     *  authoritative moderation gate: 2xx → accepted (canonical name echoed back),
     *  422 → rejected with a reason, anything else/offline → unavailable. */
    suspend fun setName(name: String): NameUpdate {
        val token = tokens.token() ?: return NameUpdate.Unavailable
        return try {
            val resp = httpClient.put("${base}identity/name") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(AppJson.encodeToString(SetNameRequest.serializer(), SetNameRequest(name)))
            }
            when {
                resp.status.isSuccess() ->
                    NameUpdate.Accepted(AppJson.decodeFromString(NameView.serializer(), resp.bodyAsText()).displayName ?: name)
                resp.status == HttpStatusCode.UnprocessableEntity ->
                    NameUpdate.Rejected(AppJson.decodeFromString(NameError.serializer(), resp.bodyAsText()).reason)
                else -> NameUpdate.Unavailable
            }
        } catch (_: Throwable) {
            NameUpdate.Unavailable
        }
    }

    /** Read the weekly board (top-N + your standing), or null on failure. */
    suspend fun leaderboard(packId: String, packVersion: Int): LeaderboardPage? {
        val token = tokens.token() ?: return null
        return try {
            val resp = httpClient.get("${base}leaderboard") {
                header(HttpHeaders.Authorization, "Bearer $token")
                parameter("pack", packId)
                parameter("version", packVersion)
            }
            if (resp.status.isSuccess()) {
                AppJson.decodeFromString(LeaderboardPage.serializer(), resp.bodyAsText())
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }
}

/** Result of reading the device's leaderboard name (MCG-91). */
sealed interface NameLookup {
    /** The server answered: [name] is the chosen name, or null if none is set yet. */
    data class Known(val name: String?) : NameLookup

    /** Couldn't reach the server (offline / no token / error) — name state unknown. */
    data object Unavailable : NameLookup
}

/** Result of setting the device's leaderboard name (MCG-91). */
sealed interface NameUpdate {
    /** Accepted; [name] is the server's canonical (cleaned) form to display. */
    data class Accepted(val name: String) : NameUpdate

    /** Rejected by moderation; [reason] is a short, player-facing explanation. */
    data class Rejected(val reason: String) : NameUpdate

    /** Couldn't reach the server — nothing was changed. */
    data object Unavailable : NameUpdate
}

/**
 * The leaderboard-name capability the UI depends on (MCG-91), kept behind an interface
 * so the app runs offline / in previews without a network. [Offline] is the inert
 * default; [ApiNameGateway] talks to the real score API.
 */
interface NameGateway {
    suspend fun current(): NameLookup
    suspend fun set(name: String): NameUpdate

    companion object {
        val Offline = object : NameGateway {
            override suspend fun current(): NameLookup = NameLookup.Unavailable
            override suspend fun set(name: String): NameUpdate = NameUpdate.Unavailable
        }
    }
}

/** Real [NameGateway] backed by the score API. */
class ApiNameGateway(private val client: ScoreApiClient) : NameGateway {
    override suspend fun current(): NameLookup = client.myName()
    override suspend fun set(name: String): NameUpdate = client.setName(name)
}
