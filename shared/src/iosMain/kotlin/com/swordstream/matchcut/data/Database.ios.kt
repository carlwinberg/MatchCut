package com.swordstream.matchcut.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.swordstream.matchcut.db.MatchCutDb

actual class DriverFactory {
    actual fun createDriver(): SqlDriver =
        NativeSqliteDriver(MatchCutDb.Schema, "matchcut.db")
}
