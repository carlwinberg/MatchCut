package com.swordstream.matchcut.data

import android.content.Context
import okio.FileSystem
import okio.Path.Companion.toPath

/** Android-side wiring for the pack store/repo (keeps okio internal to :shared). */
fun androidPackRepository(context: Context): PackRepository {
    val packsDir = (context.filesDir.absolutePath + "/packs").toPath()
    val store = FileSystemPackStore(FileSystem.SYSTEM, packsDir)
    return PackRepository(store, PackDriverFactory(context))
}
