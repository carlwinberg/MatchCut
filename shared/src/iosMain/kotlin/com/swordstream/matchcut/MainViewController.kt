package com.swordstream.matchcut

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.cadence.PlayGate
import com.swordstream.matchcut.data.ApiNameGateway
import com.swordstream.matchcut.data.DriverFactory
import com.swordstream.matchcut.data.ScoreSync
import com.swordstream.matchcut.data.createDatabase
import com.swordstream.matchcut.data.iosContentProvider
import com.swordstream.matchcut.data.scoreApiClient
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.identity.DeviceIdentity
import com.swordstream.matchcut.identity.platformDeviceKeyStore
import com.swordstream.matchcut.ui.ApiLeaderboardSource
import com.swordstream.matchcut.ui.MatchCutApp
import com.swordstream.matchcut.ui.PlayController
import com.swordstream.matchcut.ui.homeInfoFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.NSUUID
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT
import platform.UIKit.UIViewController

/**
 * iOS entrypoint (MCG-21/42/47/203/204/205) — wires the play store + engine, the
 * real offline-first content provider, device identity, and the score backend,
 * then hosts the shared Compose app. Mirrors `MainActivity` (MCG-84/61/91):
 * render local state immediately, then swap in the refreshed content/leaderboard
 * from a background coroutine once pack sync completes.
 */
fun MainViewController(): UIViewController {
    val db = createDatabase(DriverFactory())
    val engine = QuizEngine(
        db = db,
        now = { (NSDate().timeIntervalSince1970 * 1000).toLong() },
        newSessionId = { NSUUID().UUIDString },
    )

    val content = iosContentProvider()
    val today = todayIso()

    // Anonymous device key (MCG-10/204): created on first launch (Keychain/Secure
    // Enclave); its public key is the pseudonymous handle and signs each score
    // submission. Wired to the live score backend: submit + re-scored leaderboard
    // read + register.
    val identity = DeviceIdentity(platformDeviceKeyStore(), now = { (NSDate().timeIntervalSince1970 * 1000).toLong() })
    val scoreApi = scoreApiClient(SCORE_API_BASE_URL, identity.asTokenProvider())

    return ComposeUIViewController {
        // Start from local state (no network) so the UI renders instantly, then
        // sync in the background and swap in whatever it produced (MCG-84/203).
        var resolved by remember { mutableStateOf(content.local(today)) }
        LaunchedEffect(Unit) {
            resolved = withContext(Dispatchers.Default) { content.refresh(today) }
        }

        val pack = resolved.pack
        val current = CadencePolicy.currentPack(resolved.entries, today)
        val playState = PlayGate(db).stateFor(current)
        val home = homeInfoFor(pack, resolved.entries, today, playState)
        val board = remember(pack.id, pack.packVersion) {
            ApiLeaderboardSource(scoreApi, pack.id, pack.packVersion)
        }

        MatchCutApp(
            home = home,
            // Pass today so the weekly play streak advances across weeks (MCG-74).
            startSession = { PlayController(engine, pack, today) },
            handle = identity.handle,
            board = board,
            scoreSync = ScoreSync(scoreApi),
            nameGateway = ApiNameGateway(scoreApi),
            onStart = { scoreApi.register() }, // best-effort device registration
        )
    }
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
