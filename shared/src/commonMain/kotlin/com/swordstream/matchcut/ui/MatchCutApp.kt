package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.engine.SessionResult

private enum class Screen { Home, Play, Board }

/** App root (MCG-47): home → play → result → leaderboard. */
@Composable
fun MatchCutApp(
    home: HomeInfo,
    startSession: () -> PlayController,
    board: LeaderboardSource = SampleLeaderboardSource(),
) {
    MatchCutTheme {
        var screen by remember { mutableStateOf(Screen.Home) }
        var controller by remember { mutableStateOf<PlayController?>(null) }
        var handle by remember { mutableStateOf("newcomer") }
        val c = controller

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
                provisional = true, // local score not yet server-confirmed (MCG-39/11)
                rows = board.standings(handle, c?.result?.localScore ?: home.alreadyPlayedScore ?: 0),
                onHandleChange = { handle = it },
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
