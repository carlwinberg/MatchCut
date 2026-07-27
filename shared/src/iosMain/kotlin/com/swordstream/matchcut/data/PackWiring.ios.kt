package com.swordstream.matchcut.data

import com.swordstream.matchcut.PACKS_BASE_URL
import com.swordstream.matchcut.sampleManifestEntry
import com.swordstream.matchcut.samplePack
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

/** The app's Documents directory — iOS's equivalent of Android's `context.filesDir`. */
private fun iosDocumentsPath(): String =
    (NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String)

/**
 * iOS content provider (MCG-84/203): the pack store + repo + a best-effort PackSync
 * against the live pack bucket, behind [ContentProvider] — mirrors
 * `androidContentProvider`. `PackDriverFactory` needs no platform handle on iOS
 * (unlike Android's Context), and `createHttpClient()` already resolves to the
 * Darwin engine (MCG-21), so this is otherwise identical wiring.
 */
fun iosContentProvider(): ContentProvider {
    val packsDir = (iosDocumentsPath() + "/packs").toPath()
    val store = FileSystemPackStore(FileSystem.SYSTEM, packsDir)
    val repo = PackRepository(store, PackDriverFactory())
    val sync = PackSync(createHttpClient(), PACKS_BASE_URL, store)
    return ContentProvider(store, repo::load, sync, ::samplePack, ::sampleManifestEntry)
}
