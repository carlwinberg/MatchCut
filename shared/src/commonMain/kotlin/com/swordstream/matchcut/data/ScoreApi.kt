package com.swordstream.matchcut.data

import com.swordstream.matchcut.protocol.LeaderboardPage
import com.swordstream.matchcut.protocol.ScoreResult
import com.swordstream.matchcut.protocol.ScoreSubmission
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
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
