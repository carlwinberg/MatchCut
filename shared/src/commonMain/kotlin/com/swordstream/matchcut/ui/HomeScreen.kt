package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.cadence.PlayState
import com.swordstream.matchcut.cadence.WindowState
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.pack.Pack

/**
 * Everything the home screen needs, computed by the entrypoint from CadencePolicy
 * (MCG-44) + PlayGate (MCG-45) + the manifest. [title] null means no set this week.
 */
data class HomeInfo(
    val title: String?,
    val theme: String?,
    val windowLabel: String,
    val canPlay: Boolean,
    val alreadyPlayedScore: Int?,
)

/**
 * Builds [HomeInfo] from cadence (MCG-44) + the play gate (MCG-45). Pure: the
 * entrypoint supplies the manifest entries, today, the loaded pack (for title),
 * and the computed [PlayState].
 */
fun homeInfoFor(
    pack: Pack,
    entries: List<PackManifestEntry>,
    todayIso: String,
    playState: PlayState,
): HomeInfo {
    val current = CadencePolicy.currentPack(entries, todayIso)
    val windowLabel = when (val w = current?.let { CadencePolicy.windowState(it, todayIso) }) {
        is WindowState.Open -> {
            val d = CadencePolicy.daysUntil(todayIso, w.closesIso)
            when {
                d <= 0 -> "Leaderboard closes today"
                d == 1 -> "Leaderboard closes tomorrow"
                else -> "Leaderboard closes in $d days"
            }
        }
        WindowState.Closed -> "This week's leaderboard has closed"
        WindowState.Upcoming -> "Opens soon"
        null -> ""
    }
    return HomeInfo(
        title = if (current == null) null else pack.title,
        theme = if (current == null) null else pack.theme,
        windowLabel = windowLabel,
        canPlay = playState is PlayState.Playable,
        alreadyPlayedScore = (playState as? PlayState.AlreadyPlayed)?.localScore,
    )
}

/** Weekly home (MCG-47): this week's set, the leaderboard countdown, and locked states. */
@Composable
fun HomeScreen(info: HomeInfo, onPlay: () -> Unit, onLeaderboard: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Match Cut", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Text("one set a week", style = RevealStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(40.dp))

            if (info.title == null) {
                Text(
                    "No set this week — check back soon.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                return@Column
            }

            Text("This week", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                info.title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            if (info.theme != null) {
                Text(info.theme, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
            Text(info.windowLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(36.dp))

            when {
                info.alreadyPlayedScore != null -> {
                    Text("You scored ${info.alreadyPlayedScore} this week.", color = CalmCorrect, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Come back for the next drop.",
                        style = RevealStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    OutlinedButton(onClick = onLeaderboard, modifier = Modifier.fillMaxWidth()) { Text("See the leaderboard") }
                }

                info.canPlay -> {
                    Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) { Text("Play this week's set") }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onLeaderboard, modifier = Modifier.fillMaxWidth()) { Text("Leaderboard") }
                }

                else -> Text(
                    "This week's set has closed.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
