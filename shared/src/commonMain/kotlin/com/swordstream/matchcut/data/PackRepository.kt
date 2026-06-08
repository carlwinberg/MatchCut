package com.swordstream.matchcut.data

import com.swordstream.matchcut.pack.Pack
import com.swordstream.matchcut.pack.PackReader

/**
 * Loads a downloaded pack for play (MCG-46): resolve the stored file (MCG-34),
 * open it (PackDriverFactory), and read it with PackReader (MCG-37). Returns null
 * if the pack isn't synced locally.
 */
class PackRepository(
    private val store: PackStore,
    private val drivers: PackDriverFactory,
) {
    fun load(id: String, version: Int): Pack? {
        val path = store.pathFor(id, version) ?: return null
        val driver = drivers.open(path.toString())
        return try {
            PackReader(driver).read()
        } finally {
            driver.close()
        }
    }
}
