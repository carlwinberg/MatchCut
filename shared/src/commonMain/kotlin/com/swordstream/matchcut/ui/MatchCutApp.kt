package com.swordstream.matchcut.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType
import com.swordstream.matchcut.data.NameGateway
import com.swordstream.matchcut.data.NameLookup
import com.swordstream.matchcut.data.NameUpdate
import com.swordstream.matchcut.data.ScoreSync
import com.swordstream.matchcut.engine.SessionResult
import com.swordstream.matchcut.engine.SessionScore
import kotlinx.coroutines.launch

private enum class Screen { Home, Play, Board, Name }

/**
 * App root (MCG-47): home → play → result → leaderboard.
 *
 * Each surface themes itself for the "Tungsten & Paper" redesign (MCG-158): the
 * migrated screens are self-contained (own surface ground + insets), while screens not
 * yet re-skinned render inside [LegacyShell]. As each child task lands, its screen moves
 * out of the shell; the shell (and the old theme) is removed once all four are done.
 *
 * [board] reads the weekly standings; [scoreSync], when provided (it needs an auth
 * token, which is MCG-10), submits the finished run and reconciles the provisional local
 * score to the server's authoritative re-score. Both default to the offline sample
 * behaviour so the app runs before identity lands.
 */
@Composable
fun MatchCutApp(
    home: HomeInfo,
    startSession: () -> PlayController,
    handle: String = "you",
    board: LeaderboardSource = SampleLeaderboardSource(),
    scoreSync: ScoreSync? = null,
    nameGateway: NameGateway = NameGateway.Offline,
    onStart: suspend () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var screen by remember { mutableStateOf(Screen.Home) }
    var controller by remember { mutableStateOf<PlayController?>(null) }
    var sessionScore by remember { mutableStateOf<SessionScore?>(null) }
    val c = controller

    // Leaderboard-name state (MCG-91). currentName is what we know of the player's chosen
    // name; nameEditing distinguishes the post-run arcade prompt from an explicit edit;
    // nameError/nameSubmitting drive the entry screen.
    var currentName by remember { mutableStateOf<String?>(null) }
    var nameEditing by remember { mutableStateOf(false) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var nameSubmitting by remember { mutableStateOf(false) }

    // Best-effort once-per-launch hook (e.g. register the device pseudonym).
    LaunchedEffect(Unit) { onStart() }

    // Surface the device's chosen leaderboard name as soon as we know it (MCG-164), so
    // the standings show it even before a score row exists and across relaunches.
    // Best-effort; stays null offline / before the server answers.
    LaunchedEffect(nameGateway) {
        (nameGateway.current() as? NameLookup.Known)?.name?.let { currentName = it }
    }

    // Submit the finished run + reconcile provisional → confirmed (best-effort; stays
    // provisional offline / before MCG-10 wires a token).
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

    // One ranked run per weekly pack (MCG-45). The launch-time [home] predates this
    // session's run, so once it's finished its gate is stale: lock Home to the
    // already-played state rather than re-offering "Begin", so the pack can't be replayed
    // (e.g. via "Back to play" from the standings). The DB gate already covers relaunches.
    val homeInfo = c?.result?.let { home.copy(alreadyPlayedScore = it.localScore, canPlay = false) } ?: home

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            // The brand's own match cut: cross-dissolve between the dark auditorium
            // (question) and the lit page (reveal). Calm easing, no bounce (MCG-162).
            screen == Screen.Play && c != null && c.result == null -> Crossfade(
                targetState = c.reveal,
                animationSpec = tween(durationMillis = 480),
                label = "match-cut",
            ) { rev ->
                if (rev == null) {
                    PlayScreen(
                        question = c.question,
                        questionNumber = c.questionNumber,
                        totalQuestions = c.total,
                        correct = c.correct,
                        wrong = c.wrong,
                        theme = home.theme,
                        onAnswer = c::answer,
                    )
                } else {
                    RevealScreen(reveal = rev, onNext = c::next)
                }
            }

            screen == Screen.Play && c?.result != null -> ResultScreen(
                c.result!!,
                onSeeRank = {
                    // The arcade beat (MCG-91): on the way to the board, if the player has
                    // no name yet, ask for one first. Offline (name state unknown) we just
                    // go to the board — names need the server.
                    scope.launch {
                        when (val look = nameGateway.current()) {
                            is NameLookup.Known -> {
                                currentName = look.name
                                if (look.name == null) {
                                    nameEditing = false; nameError = null; screen = Screen.Name
                                } else {
                                    screen = Screen.Board
                                }
                            }
                            NameLookup.Unavailable -> screen = Screen.Board
                        }
                    }
                },
            )

            screen == Screen.Name -> NameEntryScreen(
                initial = currentName ?: "",
                postRun = !nameEditing,
                error = nameError,
                submitting = nameSubmitting,
                onSubmit = { typed ->
                    scope.launch {
                        nameSubmitting = true
                        nameError = null
                        when (val r = nameGateway.set(typed)) {
                            is NameUpdate.Accepted -> { currentName = r.name; nameSubmitting = false; screen = Screen.Board }
                            is NameUpdate.Rejected -> { nameError = r.reason; nameSubmitting = false }
                            NameUpdate.Unavailable -> { nameError = "Couldn't reach the server — try again."; nameSubmitting = false }
                        }
                    }
                },
                onDismiss = { nameError = null; screen = Screen.Board },
            )

            screen == Screen.Board -> LeaderboardScreen(
                weekTitle = home.title ?: "This week",
                issueNumber = home.issueNumber,
                theme = home.theme,
                dateIso = home.releaseDate,
                closesDate = home.closesDate,
                isOpen = home.isOpen,
                handle = handle,
                provisional = provisional, // clears once the server confirms the score
                rows = rows,
                onBack = { screen = Screen.Home },
                chosenName = currentName,
                onEditName = { existing ->
                    currentName = existing; nameEditing = true; nameError = null; screen = Screen.Name
                },
            )

            else -> HomeScreen(
                info = homeInfo,
                onPlay = { controller = startSession(); screen = Screen.Play },
                onLeaderboard = { screen = Screen.Board },
            )
        }
    }
}

/**
 * End-of-run summary (MCG-158), re-skinned for "Tungsten & Paper". Auditorium surface:
 * a "Your run" kicker, the score as a Fraunces tally, a calm celadon best-streak line,
 * the provisional note in serif, and a filled-tungsten primary action onward to the
 * standings.
 */
@Composable
private fun ResultScreen(result: SessionResult, onSeeRank: () -> Unit) {
    EditorialScreen(MatchCutSurface.Auditorium) {
        val colors = MaterialTheme.matchCut
        val type = MaterialTheme.matchCutType

        Spacer(Modifier.height(64.dp))
        Kicker("Your Run")
        Spacer(Modifier.height(12.dp))
        Text("${result.localScore} / ${result.total}", style = type.title, color = colors.textPrimary)
        if (result.bestStreak > 0) {
            Spacer(Modifier.height(10.dp))
            Text("BEST STREAK ${result.bestStreak}", style = type.label, color = colors.correct)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Provisional — the standings re-score your run.",
            style = type.standfirst,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(28.dp))
        EditorialButton("See where you rank", onClick = onSeeRank, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}
