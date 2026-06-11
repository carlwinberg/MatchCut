package com.swordstream.matchcut

import com.swordstream.matchcut.data.AppJson
import com.swordstream.matchcut.data.ContentProvider
import com.swordstream.matchcut.data.FileSystemPackStore
import com.swordstream.matchcut.data.LeaderboardWindow
import com.swordstream.matchcut.data.PackManifest
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.data.PackStore
import com.swordstream.matchcut.data.PackSync
import com.swordstream.matchcut.pack.Pack
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BASE = "https://packs.example/"
private const val TODAY = "2026-06-08" // inside the 06-05..06-12 window
private val PACK_BYTES = "a fake sqlite pack".encodeToByteArray()
private const val REAL_ID = "noir_shadows_2026-w23"

private fun manifestJson(): String {
    val entry = PackManifestEntry(
        id = REAL_ID,
        packVersion = 1,
        schemaVersion = "1.0.0",
        releaseDate = "2026-06-05",
        leaderboard = LeaderboardWindow("2026-06-05", "2026-06-12"),
        file = "$REAL_ID-1.sqlite",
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

private fun samplePack() = Pack("sample", 1, "Sample", "noir", "2026-06-05", "2026-06-05", "2026-06-12", emptyList())
private fun sampleEntry() = PackManifestEntry("sample", 1, "1.0.0", "2026-06-05", LeaderboardWindow("2026-06-05", "2026-06-12"), "sample.sqlite", 0, "")
private fun realPack() = Pack(REAL_ID, 1, "Shadows", "film-noir", "2026-06-05", "2026-06-05", "2026-06-12", emptyList())

/** A loader standing in for PackRepository.load: returns the real pack iff its file is synced. */
private fun loaderFor(store: PackStore): (String, Int) -> Pack? = { id, version ->
    if (store.pathFor(id, version) != null) realPack() else null
}

class ContentProviderTest {

    @Test
    fun local_falls_back_to_the_sample_before_any_sync() = runTest {
        val store = FileSystemPackStore(FakeFileSystem(), "/packs".toPath())
        val provider = ContentProvider(store, loaderFor(store), PackSync(offlineClient(), BASE, store), ::samplePack, ::sampleEntry)

        val content = provider.local(TODAY)
        assertEquals(listOf("sample"), content.entries.map { it.id })
        assertEquals("sample", content.pack.id)
    }

    @Test
    fun refresh_downloads_and_resolves_the_published_pack() = runTest {
        val store = FileSystemPackStore(FakeFileSystem(), "/packs".toPath())
        val provider = ContentProvider(store, loaderFor(store), PackSync(onlineClient(), BASE, store), ::samplePack, ::sampleEntry)

        val content = provider.refresh(TODAY)
        assertEquals(listOf(REAL_ID), content.entries.map { it.id })
        assertEquals(REAL_ID, content.pack.id) // the synced pack, not the sample
        assertEquals(listOf(REAL_ID), store.synced().map { it.id })
    }

    @Test
    fun manifest_is_cached_so_a_later_offline_launch_resolves_the_real_pack() = runTest {
        val fs = FakeFileSystem()
        val store = FileSystemPackStore(fs, "/packs".toPath())
        // First launch online: sync downloads + caches the manifest.
        ContentProvider(store, loaderFor(store), PackSync(onlineClient(), BASE, store), ::samplePack, ::sampleEntry).refresh(TODAY)

        // Later launch, fully offline (a fresh provider) — local() must still resolve the
        // real pack from the cached manifest + synced file, not fall back to the sample.
        val offline = ContentProvider(store, loaderFor(store), PackSync(offlineClient(), BASE, store), ::samplePack, ::sampleEntry)
        val content = offline.local(TODAY)
        assertEquals(listOf(REAL_ID), content.entries.map { it.id })
        assertEquals(REAL_ID, content.pack.id)
    }
}
