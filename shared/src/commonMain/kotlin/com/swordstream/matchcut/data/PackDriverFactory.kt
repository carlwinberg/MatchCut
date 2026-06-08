package com.swordstream.matchcut.data

import app.cash.sqldelight.db.SqlDriver

/**
 * Opens a downloaded pack SQLite (the MCG-26 pack_format) at an absolute path,
 * read-only (MCG-46). Constructed with platform deps (Android needs a Context);
 * the resulting driver is handed to PackReader. The pack file already exists —
 * the driver never creates/migrates schema.
 */
expect class PackDriverFactory {
    fun open(path: String): SqlDriver
}
