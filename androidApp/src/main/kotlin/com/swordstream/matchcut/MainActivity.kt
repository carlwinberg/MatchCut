package com.swordstream.matchcut

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

/**
 * Android entrypoint (MCG-20). Thin by design: it just hosts the shared Compose
 * [App] from the `shared` module's commonMain — all UI lives there.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            App()
        }
    }
}
