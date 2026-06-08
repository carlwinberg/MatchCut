package com.swordstream.matchcut.data

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import okio.ByteString.Companion.toByteString

/** Downloads + integrity-checks one pack against its manifest entry (MCG-34). */
class PackDownloader(
    private val httpClient: HttpClient,
    private val baseUrl: String, // packs live alongside the manifest; URL = baseUrl + entry.file
) {
    /** Returns the verified bytes, or throws if size/sha256 don't match the manifest. */
    suspend fun download(entry: PackManifestEntry): ByteArray {
        val bytes = httpClient.get(baseUrl + entry.file).readRawBytes()
        require(bytes.size.toLong() == entry.size) {
            "size ${bytes.size} != manifest ${entry.size} for ${entry.file}"
        }
        val sha = bytes.toByteString().sha256().hex()
        require(sha == entry.sha256) { "sha256 mismatch for ${entry.file}" }
        return bytes
    }
}

/**
 * Download + verify + persist one pack. Returns false and stores nothing on any
 * failure (offline, integrity mismatch) — a bad pack is never registered/attached.
 */
suspend fun downloadAndStore(
    downloader: PackDownloader,
    store: PackStore,
    entry: PackManifestEntry,
): Boolean {
    val bytes = try {
        downloader.download(entry)
    } catch (e: Throwable) {
        return false
    }
    store.save(entry, bytes)
    return true
}
