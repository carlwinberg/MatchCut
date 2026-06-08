package com.swordstream.matchcut.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

/**
 * Opens a pack at an absolute path. Android's framework helper resolves an
 * absolute `name` directly to that file, so a downloaded pack under filesDir
 * opens read-only with a no-op create/upgrade callback (the file already exists).
 */
actual class PackDriverFactory(private val context: Context) {
    actual fun open(path: String): SqlDriver {
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {}
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        val cfg = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(path)
            .callback(callback)
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(cfg)
        return AndroidSqliteDriver(helper)
    }
}
