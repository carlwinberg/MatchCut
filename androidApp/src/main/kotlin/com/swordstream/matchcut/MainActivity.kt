package com.swordstream.matchcut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.cadence.PlayGate
import com.swordstream.matchcut.data.DriverFactory
import com.swordstream.matchcut.data.androidContentProvider
import com.swordstream.matchcut.data.createDatabase
import com.swordstream.matchcut.data.ApiNameGateway
import com.swordstream.matchcut.data.ScoreSync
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
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Android entrypoint (MCG-20/42/46/47): wires the play store + engine, computes
 * the weekly home (cadence + gate), and hosts the shared Compose app.
 *
 * Content is resolved via [androidContentProvider] (MCG-84): on launch we render the
 * locally-available content immediately (cached manifest + already-synced packs, or
 * the bundled sample), then run a best-effort pack sync in the background and swap in
 * the result. So the app is always playable offline and picks up newly-published
 * weekly packs when online.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val db = createDatabase(DriverFactory(applicationContext))
        val engine = QuizEngine(
            db = db,
            now = { System.currentTimeMillis() },
            newSessionId = { UUID.randomUUID().toString() },
        )

        val content = androidContentProvider(applicationContext)
        val today = todayIso()

        // Anonymous device key (MCG-10): created on first launch; its public key is the
        // pseudonymous handle and signs each score submission. Wired to the live score
        // backend (MCG-68): submit + re-scored leaderboard read + register.
        val identity = DeviceIdentity(platformDeviceKeyStore(), now = { System.currentTimeMillis() })
        val scoreApi = scoreApiClient(SCORE_API_BASE_URL, identity.asTokenProvider())

        setContent {
            // Start from local state (no network) so the UI renders instantly, then
            // sync in the background and swap in whatever it produced (MCG-84).
            var resolved by remember { mutableStateOf(content.local(today)) }
            LaunchedEffect(Unit) {
                resolved = withContext(Dispatchers.IO) { content.refresh(today) }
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
                startSession = { PlayController(engine, pack, today) }, // today → weekly streak (MCG-74)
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
        // Locale.ROOT on both calls is load-bearing: Calendar.getInstance(tz) defaults to
        // Locale.getDefault(), which on a Thai device is a Buddhist calendar (YEAR 2569,
        // not 2026), and "%d".format defaults to the device locale too, emitting
        // non-ASCII digits (e.g. Arabic-Indic) — either yields an ISO string that breaks
        // the lexicographic window comparison and the server's date check.
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.ROOT)
        return String.format(
            Locale.ROOT,
            "%04d-%02d-%02d",
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH),
        )
    }
}
