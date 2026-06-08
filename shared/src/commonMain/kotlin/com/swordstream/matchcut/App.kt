package com.swordstream.matchcut

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.swordstream.matchcut.ui.MatchCutTheme

/**
 * Shared root Compose UI for Match Cut. Wraps everything in [MatchCutTheme]
 * (MCG-40). The real play/reveal screens land in MCG-41/42; this is the themed
 * placeholder.
 */
@Composable
fun App() {
    MatchCutTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Match Cut")
            }
        }
    }
}
