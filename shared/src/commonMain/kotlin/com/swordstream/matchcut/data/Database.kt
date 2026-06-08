package com.swordstream.matchcut.data

import app.cash.sqldelight.db.SqlDriver
import com.swordstream.matchcut.db.MatchCutDb

/** Platform SQL driver factory. Android actual = AndroidSqliteDriver; iOS actual lands in MCG-21. */
expect class DriverFactory {
    fun createDriver(): SqlDriver
}

/**
 * Opens the SQLDelight database (MCG-22 skeleton). The local store as the source
 * of truth for play — schema, sessions, scoring — is built out in MCG-5.
 */
fun createDatabase(factory: DriverFactory): MatchCutDb = MatchCutDb(factory.createDriver())
