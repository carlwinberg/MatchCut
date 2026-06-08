package com.swordstream.matchcut.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import co.touchlab.sqliter.DatabaseConfiguration

/**
 * Opens a pack at an absolute path via SQLiter's basePath/name split. The pack
 * already exists, so `create` is a no-op and the version matches the pack_format
 * `user_version` (1).
 */
actual class PackDriverFactory {
    actual fun open(path: String): SqlDriver {
        val dir = path.substringBeforeLast('/')
        val name = path.substringAfterLast('/')
        return NativeSqliteDriver(
            DatabaseConfiguration(
                name = name,
                version = 1,
                create = {},
                extendedConfig = DatabaseConfiguration.Extended(basePath = dir),
            ),
        )
    }
}
