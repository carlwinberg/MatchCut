package com.swordstream.matchcut.data

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.swordstream.matchcut.db.MatchCutDb

actual class DriverFactory(private val context: Context) {
    actual fun createDriver(): SqlDriver =
        AndroidSqliteDriver(MatchCutDb.Schema, context, "matchcut.db")
}
