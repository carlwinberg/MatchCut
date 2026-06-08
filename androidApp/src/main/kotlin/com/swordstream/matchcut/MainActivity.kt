package com.swordstream.matchcut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.swordstream.matchcut.data.DriverFactory
import com.swordstream.matchcut.data.androidPackRepository
import com.swordstream.matchcut.data.createDatabase
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.ui.MatchCutApp
import com.swordstream.matchcut.ui.PlayController
import java.util.UUID

/**
 * Android entrypoint (MCG-20/42/46): wires the real play store + engine and hosts
 * the shared Compose app. Plays the downloaded pack if it has synced (MCG-46),
 * else falls back to the in-code sample.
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

        val controller = PlayController(engine, pack)
        setContent { MatchCutApp(controller) }
    }
}
