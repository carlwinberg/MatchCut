package com.swordstream.matchcut.data

import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.pack.Pack

/**
 * Resolves the content the home screen plays (MCG-84): the cadence manifest entries
 * plus the loaded pack for "this week".
 *
 * Offline-first — [local] reads only the cached manifest + already-synced packs (no
 * network); [refresh] runs a best-effort [PackSync] first (poll manifest → download +
 * verify new packs, cache the manifest) and then resolves locally. Both fall back to
 * the bundled sample when nothing is synced yet, so the app is always playable, and
 * `PackSync` is offline-safe (a failed sync leaves the local set intact).
 *
 * This is the wiring that was missing: before MCG-84 nothing ever called `sync()`, so
 * the store stayed empty and the app only ever played the in-code `samplePack()`.
 */
class ContentProvider(
    private val store: PackStore,
    private val loadPack: (id: String, version: Int) -> Pack?,
    private val sync: PackSync,
    private val samplePack: () -> Pack,
    private val sampleEntry: () -> PackManifestEntry,
) {
    data class Content(val entries: List<PackManifestEntry>, val pack: Pack)

    /** Resolve from local state only (cached manifest + synced packs); never touches the network. */
    fun local(todayIso: String): Content {
        val entries = store.cachedManifest()?.packs?.takeIf { it.isNotEmpty() } ?: listOf(sampleEntry())
        val current = CadencePolicy.currentPack(entries, todayIso)
        val pack = current?.let { loadPack(it.id, it.packVersion) } ?: samplePack()
        return Content(entries, pack)
    }

    /** Best-effort sync, then resolve locally. Safe to call on every app start. */
    suspend fun refresh(todayIso: String): Content {
        sync.sync()
        return local(todayIso)
    }
}
