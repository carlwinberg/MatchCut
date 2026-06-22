package com.swordstream.matchcut

import androidx.compose.ui.window.ComposeUIViewController
import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.cadence.PlayGate
import com.swordstream.matchcut.data.DriverFactory
import com.swordstream.matchcut.data.createDatabase
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.ui.MatchCutApp
import com.swordstream.matchcut.ui.PlayController
import com.swordstream.matchcut.ui.homeInfoFor
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.NSUUID
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT
import platform.UIKit.UIViewController

/**
 * iOS entrypoint (MCG-21/42/47) — wires the play store + engine, computes the
 * weekly home, and hosts the shared Compose app. iOS is not shipped in v1; this
 * keeps the KMP path honest. (Real pack source / store wiring lands with iOS.)
 */
fun MainViewController(): UIViewController {
    val db = createDatabase(DriverFactory())
    val engine = QuizEngine(
        db = db,
        now = { (NSDate().timeIntervalSince1970 * 1000).toLong() },
        newSessionId = { NSUUID().UUIDString },
    )

    val pack = samplePack()
    val entries = listOf(sampleManifestEntry())
    val today = todayIso()
    val current = CadencePolicy.currentPack(entries, today)
    val playState = PlayGate(db).stateFor(current)
    val home = homeInfoFor(pack, entries, today, playState)

    // Pass today so the weekly play streak advances across weeks (MCG-74).
    return ComposeUIViewController { MatchCutApp(home = home, startSession = { PlayController(engine, pack, today) }) }
}

private fun todayIso(): String {
    // Cadence/leaderboard windows are whole-day UTC and the server enforces them in
    // UTC, so "today" must be the UTC date — not the device-local one (MCG-71).
    val formatter = NSDateFormatter().apply {
        dateFormat = "yyyy-MM-dd"
        // Pin to the POSIX (Gregorian) locale: with the device's default locale a
        // non-Gregorian calendar (e.g. Buddhist on a Thai device) renders `yyyy` as the
        // era year — 2569, not 2026 — producing a wrong ISO date that breaks the cadence
        // window and the server's date check. (Apple's guidance for fixed-format dates.)
        locale = NSLocale(localeIdentifier = "en_US_POSIX")
        timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
    }
    return formatter.stringFromDate(NSDate())
}
