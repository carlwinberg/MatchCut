package com.swordstream.matchcut

import com.swordstream.matchcut.data.FileSystemPackStore
import com.swordstream.matchcut.data.LeaderboardWindow
import com.swordstream.matchcut.data.PackDownloader
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.data.downloadAndStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.toByteString
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val BASE_URL = "https://packs.example/"

private fun entryFor(bytes: ByteArray) = PackManifestEntry(
    id = "noir_shadows_2026-w23",
    packVersion = 1,
    schemaVersion = "1.0.0",
    releaseDate = "2026-06-05",
    leaderboard = LeaderboardWindow("2026-06-05", "2026-06-12"),
    file = "noir_shadows_2026-w23-1.sqlite",
    size = bytes.size.toLong(),
    sha256 = bytes.toByteString().sha256().hex(),
)

private fun clientServing(bytes: ByteArray) = HttpClient(MockEngine {
    respond(ByteReadChannel(bytes), HttpStatusCode.OK)
})

class PackDownloaderTest {

    @Test
    fun valid_pack_is_downloaded_verified_and_stored() = runTest {
        val bytes = "a fake sqlite pack".encodeToByteArray()
        val entry = entryFor(bytes)
        val fs = FakeFileSystem()
        val dir = "/packs".toPath()
        val store = FileSystemPackStore(fs, dir)

        val ok = downloadAndStore(PackDownloader(clientServing(bytes), BASE_URL), store, entry)

        assertTrue(ok)
        assertTrue(fs.exists(dir / entry.file))
        assertEquals(bytes.toList(), fs.read(dir / entry.file) { readByteArray() }.toList())
        assertEquals(listOf("noir_shadows_2026-w23"), store.synced().map { it.id })
    }

    @Test
    fun corrupted_pack_is_rejected_and_not_stored() = runTest {
        val real = "the real pack bytes".encodeToByteArray()
        val entry = entryFor(real)                 // manifest sha256/size describe `real`
        val tampered = "tampered bytes!!!!!".encodeToByteArray()
        val fs = FakeFileSystem()
        val dir = "/packs".toPath()
        val store = FileSystemPackStore(fs, dir)

        val ok = downloadAndStore(PackDownloader(clientServing(tampered), BASE_URL), store, entry)

        assertFalse(ok)                            // sha256 (or size) mismatch
        assertFalse(fs.exists(dir / entry.file))   // nothing persisted
        assertTrue(store.synced().isEmpty())       // nothing registered
    }
}
