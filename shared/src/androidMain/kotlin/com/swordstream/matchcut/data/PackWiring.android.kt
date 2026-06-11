package com.swordstream.matchcut.data

import android.content.Context
import com.swordstream.matchcut.PACKS_BASE_URL
import com.swordstream.matchcut.sampleManifestEntry
import com.swordstream.matchcut.samplePack
import okio.FileSystem
import okio.Path.Companion.toPath

/** Android-side wiring for the pack store/repo (keeps okio internal to :shared). */
fun androidPackRepository(context: Context): PackRepository {
    val packsDir = (context.filesDir.absolutePath + "/packs").toPath()
    val store = FileSystemPackStore(FileSystem.SYSTEM, packsDir)
    return PackRepository(store, PackDriverFactory(context))
}

/**
 * Android content provider (MCG-84): the pack store + repo + a best-effort PackSync
 * against the live pack bucket, behind [ContentProvider]. This is what actually wires
 * weekly-pack delivery into the app — call refresh() on app start.
 */
fun androidContentProvider(context: Context): ContentProvider {
    val packsDir = (context.filesDir.absolutePath + "/packs").toPath()
    val store = FileSystemPackStore(FileSystem.SYSTEM, packsDir)
    val repo = PackRepository(store, PackDriverFactory(context))
    val sync = PackSync(createHttpClient(), PACKS_BASE_URL, store)
    return ContentProvider(store, repo::load, sync, ::samplePack, ::sampleManifestEntry)
}
