package com.swordstream.matchcut

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Shared root Compose UI for Match Cut. Lives in commonMain so every platform
 * entrypoint (Android Activity — MCG-20; iOS UIViewController — MCG-21) renders
 * the same surface. Placeholder for the scaffold; the real play/reveal UI is MCG-6.
 */
@Composable
fun App() {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Match Cut")
            }
        }
    }
}
