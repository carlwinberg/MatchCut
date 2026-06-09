package com.swordstream.matchcut.server.pack

import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest

/** No pack with this id+version exists in the manifest — a client/404 condition. */
class PackNotFoundException(packId: String, packVersion: Int) :
    RuntimeException("no manifest entry for $packId v$packVersion")

/**
 * Fetches the pack-delivery manifest and pack files from the bucket and verifies
 * integrity (MCG-57). A size/sha256 mismatch **fails closed** — the re-scorer never
 * scores against an unverified key. [baseUrl] must end in a slash.
 */
class PackFetcher(
    private val baseUrl: String,
    private val http: HttpClient = HttpClient.newHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun fetchManifest(): Manifest {
        val body = getString("${baseUrl}manifest.json")
        return json.decodeFromString(Manifest.serializer(), body)
    }

    /** Download + verify the pack for ([packId], [packVersion]) against its manifest entry. */
    fun fetchVerifiedPack(packId: String, packVersion: Int): ByteArray {
        val entry = fetchManifest().packs.firstOrNull { it.id == packId && it.packVersion == packVersion }
            ?: throw PackNotFoundException(packId, packVersion)
        val bytes = getBytes(baseUrl + entry.file)
        require(bytes.size.toLong() == entry.size) {
            "size ${bytes.size} != manifest ${entry.size} for ${entry.file}"
        }
        val sha = sha256Hex(bytes)
        require(sha == entry.sha256) { "sha256 mismatch for ${entry.file}: $sha != ${entry.sha256}" }
        return bytes
    }

    private fun getString(url: String): String {
        val resp = http.send(request(url), HttpResponse.BodyHandlers.ofString())
        require(resp.statusCode() == 200) { "GET $url -> HTTP ${resp.statusCode()}" }
        return resp.body()
    }

    private fun getBytes(url: String): ByteArray {
        val resp = http.send(request(url), HttpResponse.BodyHandlers.ofByteArray())
        require(resp.statusCode() == 200) { "GET $url -> HTTP ${resp.statusCode()}" }
        return resp.body()
    }

    private fun request(url: String) = HttpRequest.newBuilder(URI.create(url)).GET().build()

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
