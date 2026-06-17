package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.data.ScoreSync
import com.swordstream.matchcut.engine.SessionResult
import com.swordstream.matchcut.engine.SessionScore

private enum class Screen { Home, Play, Board }

/**
 * App root (MCG-47): home → play → result → leaderboard.
 *
 * [board] reads the weekly standings; [scoreSync], when provided (it needs an auth
 * token, which is MCG-10), submits the finished run and reconciles the provisional
 * local score to the server's authoritative re-score. Both default to the offline
 * sample behaviour so the app runs before identity lands.
 */
@Composable
fun MatchCutApp(
    home: HomeInfo,
    startSession: () -> PlayController,
    handle: String = "you",
    board: LeaderboardSource = SampleLeaderboardSource(),
    scoreSync: ScoreSync? = null,
    onStart: suspend () -> Unit = {},
) {
    MatchCutTheme {
        var screen by remember { mutableStateOf(Screen.Home) }
        var controller by remember { mutableStateOf<PlayController?>(null) }
        var sessionScore by remember { mutableStateOf<SessionScore?>(null) }
        val c = controller

        // Best-effort once-per-launch hook (e.g. register the device pseudonym).
        LaunchedEffect(Unit) { onStart() }

        // Submit the finished run + reconcile provisional → confirmed (best-effort;
        // stays provisional offline / before MCG-10 wires a token).
        val result = c?.result
        LaunchedEffect(result, scoreSync) {
            sessionScore = when {
                result == null -> null
                scoreSync != null -> scoreSync.submitAndReconcile(result)
                else -> SessionScore.Provisional(result.localScore)
            }
        }
        val scoreToShow = sessionScore?.display ?: home.alreadyPlayedScore ?: 0
        val provisional = sessionScore?.isConfirmed?.not() ?: true
        val rows by produceState(emptyList<LeaderboardRow>(), screen, handle, scoreToShow) {
            value = if (screen == Screen.Board) board.standings(handle, scoreToShow) else emptyList()
        }

        // Paint the paper full-bleed (behind the status + navigation bars), then inset
        // the actual content to the safe-drawing area. targetSdk 35 is edge-to-edge by
        // default, so without this the bottom controls (Play's "Next", the leaderboard
        // "Back") render under the navigation bar and can't be tapped (MCG-89).
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                when {
                    screen == Screen.Play && c != null && c.result == null -> PlayScreen(
                        question = c.question,
                        questionNumber = c.questionNumber,
                        totalQuestions = c.total,
                        streak = c.streak,
                        reveal = c.reveal,
                        onAnswer = c::answer,
                        onNext = c::next,
                    )

                    screen == Screen.Play && c?.result != null -> ResultScreen(c.result!!, onSeeRank = { screen = Screen.Board })

                    screen == Screen.Board -> LeaderboardScreen(
                        weekTitle = home.title ?: "This week",
                        handle = handle,
                        provisional = provisional, // clears once the server confirms the score
                        rows = rows,
                        onBack = { screen = Screen.Home },
                    )

                    else -> HomeScreen(
                        info = home,
                        onPlay = { controller = startSession(); screen = Screen.Play },
                        onLeaderboard = { screen = Screen.Board },
                    )
                }
            }
        }
    }
}

@Composable
private fun ResultScreen(result: SessionResult, onSeeRank: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Nice run", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(16.dp))
            Text(
                "${result.localScore} / ${result.total}",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(10.dp))
            if (result.bestStreak > 0) {
                Text("best streak ${result.bestStreak}", color = CalmCorrect, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "Provisional — the leaderboard re-scores your run.",
                style = RevealStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Button(onClick = onSeeRank) { Text("See where you rank") }
        }
    }
}
