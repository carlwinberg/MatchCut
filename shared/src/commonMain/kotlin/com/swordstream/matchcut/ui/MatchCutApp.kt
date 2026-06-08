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

/** App root (MCG-42/43): play → result → leaderboard. */
@Composable
fun MatchCutApp(
    controller: PlayController,
    board: LeaderboardSource = SampleLeaderboardSource(),
) {
    MatchCutTheme {
        var handle by remember { mutableStateOf("newcomer") }
        var showBoard by remember { mutableStateOf(false) }
        val result = controller.result

        when {
            result != null && showBoard -> LeaderboardScreen(
                weekTitle = "Shadows & Venetian Blinds",
                handle = handle,
                provisional = true, // local score not yet server-confirmed (MCG-39/11)
                rows = board.standings(handle, result.localScore),
                onHandleChange = { handle = it },
                onBack = { showBoard = false },
            )

            result != null -> ResultScreen(result, onSeeRank = { showBoard = true })

            else -> PlayScreen(
                question = controller.question,
                questionNumber = controller.questionNumber,
                totalQuestions = controller.total,
                streak = controller.streak,
                reveal = controller.reveal,
                onAnswer = controller::answer,
                onNext = controller::next,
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
