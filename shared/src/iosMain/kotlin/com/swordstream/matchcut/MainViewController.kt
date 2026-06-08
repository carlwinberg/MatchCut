package com.swordstream.matchcut

import androidx.compose.ui.window.ComposeUIViewController
import com.swordstream.matchcut.data.DriverFactory
import com.swordstream.matchcut.data.createDatabase
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.ui.MatchCutApp
import com.swordstream.matchcut.ui.PlayController
import platform.Foundation.NSDate
import platform.Foundation.NSUUID
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIViewController

/**
 * iOS entrypoint (MCG-21/42) — wires the play store + engine and hosts the shared
 * Compose app. iOS is not shipped in v1; this keeps the KMP path honest.
 */
fun MainViewController(): UIViewController {
    val db = createDatabase(DriverFactory())
    val engine = QuizEngine(
        db = db,
        now = { (NSDate().timeIntervalSince1970 * 1000).toLong() },
        newSessionId = { NSUUID().UUIDString },
    )
    val controller = PlayController(engine, samplePack())
    return ComposeUIViewController { MatchCutApp(controller) }
}
