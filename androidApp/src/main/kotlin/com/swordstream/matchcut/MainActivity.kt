package com.swordstream.matchcut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.cadence.PlayGate
import com.swordstream.matchcut.data.DriverFactory
import com.swordstream.matchcut.data.androidPackRepository
import com.swordstream.matchcut.data.createDatabase
import com.swordstream.matchcut.data.ScoreSync
import com.swordstream.matchcut.data.scoreApiClient
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.identity.DeviceIdentity
import com.swordstream.matchcut.identity.platformDeviceKeyStore
import com.swordstream.matchcut.ui.ApiLeaderboardSource
import com.swordstream.matchcut.ui.MatchCutApp
import com.swordstream.matchcut.ui.PlayController
import com.swordstream.matchcut.ui.homeInfoFor
import java.util.Calendar
import java.util.UUID

/**
 * Android entrypoint (MCG-20/42/46/47): wires the play store + engine, computes
 * the weekly home (cadence + gate), and hosts the shared Compose app. Plays the
 * downloaded pack if synced (MCG-46), else the in-code sample.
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

        val repo = androidPackRepository(applicationContext)
        val pack = repo.load("noir_shadows_2026-w23", 1) ?: samplePack()

        val entries = listOf(sampleManifestEntry())
        val today = todayIso()
        val current = CadencePolicy.currentPack(entries, today)
        val playState = PlayGate(db).stateFor(current)
        val home = homeInfoFor(pack, entries, today, playState)

        // Anonymous device key (MCG-10): created on first launch; its public key is the
        // pseudonymous handle and signs each score submission. Wired to the live score
        // backend (MCG-68): submit + re-scored leaderboard read + register.
        val identity = DeviceIdentity(platformDeviceKeyStore(), now = { System.currentTimeMillis() })
        val scoreApi = scoreApiClient(SCORE_API_BASE_URL, identity.asTokenProvider())
        val board = ApiLeaderboardSource(scoreApi, pack.id, pack.packVersion)

        setContent {
            MatchCutApp(
                home = home,
                startSession = { PlayController(engine, pack) },
                handle = identity.handle,
                board = board,
                scoreSync = ScoreSync(scoreApi),
                onStart = { scoreApi.register() }, // best-effort device registration
            )
        }
    }

    private fun todayIso(): String {
        val c = Calendar.getInstance()
        return "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }
}
