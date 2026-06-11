package com.swordstream.matchcut.data

import io.ktor.client.HttpClient

/** Outcome of a sync pass. */
data class SyncResult(
    val ok: Boolean,
    val downloaded: List<String>,
    val reason: String? = null,
)

/**
 * Offline-first pack sync (MCG-35): poll the manifest → diff against local →
 * download/verify/register what's new. Opportunistic and idempotent — call it on
 * app start and when connectivity returns; calling it repeatedly is safe.
 *
 * **Invariant:** this is the *only* networked moment on the pack-delivery surface.
 * Play and reveal read **only** local packs (via [PackStore]) and never touch the
 * network. Any sync failure (offline, bad manifest, integrity mismatch) leaves the
 * local pack set intact and fully playable — sync never bricks offline play. Pack
 * delivery is a read-only static surface, separate from the authenticated score
 * API (MCG-11).
 */
class PackSync(
    httpClient: HttpClient,
    private val baseUrl: String, // manifest + packs live here, e.g. https://packs.example/
    private val store: PackStore,
    manifestFileName: String = "manifest.json",
) {
    private val manifestClient = PackManifestClient(httpClient, baseUrl + manifestFileName)
    private val downloader = PackDownloader(httpClient, baseUrl)

    suspend fun sync(): SyncResult {
        val manifest = try {
            manifestClient.fetchManifest()
        } catch (e: Throwable) {
            return SyncResult(ok = false, downloaded = emptyList(), reason = "manifest unavailable")
        }
        // Cache the manifest so cadence (current pack + leaderboard window) resolves
        // offline on later launches, not just the bundled sample (MCG-84).
        store.saveManifest(manifest)

        val downloaded = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (entry in packsToDownload(manifest, store.synced())) {
            if (downloadAndStore(downloader, store, entry)) downloaded += entry.id else failed += entry.id
        }
        return SyncResult(
            ok = failed.isEmpty(),
            downloaded = downloaded,
            reason = if (failed.isEmpty()) null else "failed: $failed",
        )
    }
}
