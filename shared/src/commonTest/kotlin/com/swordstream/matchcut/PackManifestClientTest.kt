package com.swordstream.matchcut

import com.swordstream.matchcut.data.PackManifestClient
import com.swordstream.matchcut.data.SyncedPack
import com.swordstream.matchcut.data.packsToDownload
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val MANIFEST_JSON = """
{
  "manifestVersion": 1,
  "packs": [
    {
      "id": "noir_shadows_2026-w23",
      "packVersion": 1,
      "schemaVersion": "1.0.0",
      "releaseDate": "2026-06-05",
      "leaderboard": { "opens": "2026-06-05", "closes": "2026-06-12" },
      "file": "noir_shadows_2026-w23-1.sqlite",
      "size": 32768,
      "sha256": "abc123"
    }
  ]
}
"""

private fun clientReturning(body: String, status: HttpStatusCode = HttpStatusCode.OK) =
    HttpClient(MockEngine { respond(body, status, headersOf(HttpHeaders.ContentType, "application/json")) })

private fun clientFailing() = HttpClient(MockEngine { throw RuntimeException("offline") })

class PackManifestClientTest {

    @Test
    fun parses_manifest() = runTest {
        val manifest = PackManifestClient(clientReturning(MANIFEST_JSON), "https://example/manifest.json")
            .fetchManifest()
        assertEquals(1, manifest.manifestVersion)
        assertEquals(1, manifest.packs.size)
        val e = manifest.packs.single()
        assertEquals("noir_shadows_2026-w23", e.id)
        assertEquals(1, e.packVersion)
        assertEquals("abc123", e.sha256)
        assertEquals("2026-06-12", e.leaderboard.closes)
    }

    @Test
    fun offline_fetch_fails_loudly() = runTest {
        assertFailsWith<Throwable> {
            PackManifestClient(clientFailing(), "https://example/manifest.json").fetchManifest()
        }
    }

    @Test
    fun diff_downloads_new_then_nothing_when_in_sync() = runTest {
        val manifest = PackManifestClient(clientReturning(MANIFEST_JSON), "https://example/manifest.json")
            .fetchManifest()

        // Nothing local -> download the pack.
        assertEquals(listOf("noir_shadows_2026-w23"), packsToDownload(manifest, emptyList()).map { it.id })

        val file = "noir_shadows_2026-w23-1.sqlite"

        // Same version + sha -> nothing to do.
        val inSync = SyncedPack("noir_shadows_2026-w23", 1, "abc123", file)
        assertTrue(packsToDownload(manifest, listOf(inSync)).isEmpty())

        // Older local version -> re-download.
        val stale = SyncedPack("noir_shadows_2026-w23", 0, "old", file)
        assertEquals(1, packsToDownload(manifest, listOf(stale)).size)

        // Same version but changed sha -> re-download.
        val changed = SyncedPack("noir_shadows_2026-w23", 1, "different", file)
        assertEquals(1, packsToDownload(manifest, listOf(changed)).size)
    }
}
