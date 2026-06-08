package com.swordstream.matchcut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.swordstream.matchcut.data.DriverFactory
import com.swordstream.matchcut.data.createDatabase
import com.swordstream.matchcut.engine.QuizEngine
import com.swordstream.matchcut.ui.MatchCutApp
import com.swordstream.matchcut.ui.PlayController
import java.util.UUID

/**
 * Android entrypoint (MCG-20/42): wires the real play store + engine and hosts
 * the shared Compose app over a sample pack (real pack source is MCG-7).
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
        val controller = PlayController(engine, samplePack())
        setContent { MatchCutApp(controller) }
    }
}
