package com.swordstream.matchcut

import com.swordstream.matchcut.data.AppJson
import com.swordstream.matchcut.data.FileSystemPackStore
import com.swordstream.matchcut.data.LeaderboardWindow
import com.swordstream.matchcut.data.PackManifest
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.data.PackSync
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val BASE = "https://packs.example/"
private val PACK_BYTES = "a fake sqlite pack".encodeToByteArray()

private fun manifestJson(): String {
    val entry = PackManifestEntry(
        id = "noir_shadows_2026-w23",
        packVersion = 1,
        schemaVersion = "1.0.0",
        releaseDate = "2026-06-05",
        leaderboard = LeaderboardWindow("2026-06-05", "2026-06-12"),
        file = "noir_shadows_2026-w23-1.sqlite",
        size = PACK_BYTES.size.toLong(),
        sha256 = PACK_BYTES.toByteString().sha256().hex(),
    )
    return AppJson.encodeToString(PackManifest.serializer(), PackManifest(1, listOf(entry)))
}

private fun onlineClient() = HttpClient(MockEngine { request ->
    when {
        request.url.encodedPath.endsWith("manifest.json") ->
            respond(manifestJson(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        request.url.encodedPath.endsWith(".sqlite") ->
            respond(ByteReadChannel(PACK_BYTES), HttpStatusCode.OK)
        else -> respond("not found", HttpStatusCode.NotFound)
    }
})

private fun offlineClient() = HttpClient(MockEngine { throw RuntimeException("offline") })

class PackSyncTest {

    @Test
    fun full_sync_downloads_and_registers_then_is_idempotent() = runTest {
        val fs = FakeFileSystem()
        val store = FileSystemPackStore(fs, "/packs".toPath())
        val sync = PackSync(onlineClient(), BASE, store)

        val first = sync.sync()
        assertTrue(first.ok)
        assertEquals(listOf("noir_shadows_2026-w23"), first.downloaded)
        assertEquals(listOf("noir_shadows_2026-w23"), store.synced().map { it.id })

        // Second pass: already in sync -> downloads nothing, still ok.
        val second = sync.sync()
        assertTrue(second.ok)
        assertTrue(second.downloaded.isEmpty())
        assertEquals(1, store.synced().size)
    }

    @Test
    fun offline_sync_is_not_fatal_and_keeps_local_packs() = runTest {
        val fs = FakeFileSystem()
        val store = FileSystemPackStore(fs, "/packs".toPath())

        // Start fully offline: no manifest, nothing downloaded, no crash.
        val offline = PackSync(offlineClient(), BASE, store).sync()
        assertFalse(offline.ok)
        assertTrue(store.synced().isEmpty())

        // Come online and sync; then go offline again — local set survives.
        assertTrue(PackSync(onlineClient(), BASE, store).sync().ok)
        assertEquals(1, store.synced().size)
        val laterOffline = PackSync(offlineClient(), BASE, store).sync()
        assertFalse(laterOffline.ok)
        assertEquals(1, store.synced().size) // still playable offline
    }
}
