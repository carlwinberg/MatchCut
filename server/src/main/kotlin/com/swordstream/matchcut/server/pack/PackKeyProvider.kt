package com.swordstream.matchcut.server.pack

import com.swordstream.matchcut.server.db.PackRepository
import java.util.concurrent.ConcurrentHashMap

/**
 * The re-scorer's source of pack keys (MCG-57). On first request for a
 * (packId, packVersion) it fetches + verifies the built pack, reads the answer key
 * and authored window, upserts the Postgres `pack` window row, and caches the key.
 * A pack key is immutable per version, so the cache never needs invalidation.
 */
class PackKeyProvider(
    private val fetcher: PackFetcher,
    private val packs: PackRepository,
    private val reader: (ByteArray) -> PackKey = PackKeyReader::read,
) {
    private val cache = ConcurrentHashMap<String, PackKey>()

    fun keyFor(packId: String, packVersion: Int): PackKey =
        cache.computeIfAbsent(cacheKey(packId, packVersion)) {
            val bytes = fetcher.fetchVerifiedPack(packId, packVersion)
            val key = reader(bytes)
            packs.upsert(key)
            key
        }

    private fun cacheKey(packId: String, packVersion: Int) = "$packId:$packVersion"
}
