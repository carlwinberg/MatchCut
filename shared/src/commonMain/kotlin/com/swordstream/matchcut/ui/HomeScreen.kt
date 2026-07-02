package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.cadence.CadencePolicy
import com.swordstream.matchcut.cadence.PlayState
import com.swordstream.matchcut.cadence.WindowState
import com.swordstream.matchcut.data.PackManifestEntry
import com.swordstream.matchcut.pack.Pack
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType

/**
 * Everything the home "This Week" masthead needs, computed by the entrypoint from
 * CadencePolicy (MCG-44) + PlayGate (MCG-45) + the loaded pack. [title] null means no
 * set this week. [standing] is last week's placement when known — it is never
 * fabricated, so the returning line only shows once a real rank is plumbed in.
 */
data class HomeInfo(
    val title: String?,
    val theme: String?,
    val issueNumber: Int?,
    val releaseDate: String?,
    val closesDate: String?,
    val questionCount: Int,
    val isOpen: Boolean,
    val canPlay: Boolean,
    val alreadyPlayedScore: Int?,
    val standing: Int? = null,
)

/**
 * Builds [HomeInfo] from cadence (MCG-44) + the play gate (MCG-45). Pure: the entrypoint
 * supplies the manifest entries, today, the loaded pack, and the computed [PlayState].
 */
fun homeInfoFor(
    pack: Pack,
    entries: List<PackManifestEntry>,
    todayIso: String,
    playState: PlayState,
    standing: Int? = null,
): HomeInfo {
    val current = CadencePolicy.currentPack(entries, todayIso)
    val live = current != null
    val isOpen = current?.let { CadencePolicy.windowState(it, todayIso) } is WindowState.Open
    return HomeInfo(
        title = if (live) pack.title else null,
        theme = if (live) pack.theme else null,
        issueNumber = issueNumberFromPackId(pack.id),
        releaseDate = pack.releaseDate,
        closesDate = pack.leaderboardCloses,
        questionCount = pack.questions.size,
        isOpen = isOpen,
        // Only offer a run while the window is open. A completed session locks play
        // (AlreadyPlayed); a closed window falls through to the "set has closed" copy
        // instead of the old bug where a just-closed current pack still showed "Begin"
        // and then failed submit with 409 WindowClosed (MCG-167).
        canPlay = playState is PlayState.Playable && isOpen,
        alreadyPlayedScore = (playState as? PlayState.AlreadyPlayed)?.localScore,
        standing = standing,
    )
}

/**
 * The weekly home as a periodical masthead (MCG-160). Auditorium surface: wordmark,
 * tungsten hairline, issue line, then "This Week" set as a cover — kicker, Fraunces
 * title, a serif standfirst, a caps meta line — structured by rules, not cards. The
 * primary "Begin" is a filled-tungsten plate; Archive / Standings sit quietly below.
 */
@Composable
fun HomeScreen(info: HomeInfo, onPlay: () -> Unit, onLeaderboard: () -> Unit) {
    EditorialScreen(MatchCutSurface.Auditorium) {
        val colors = MaterialTheme.matchCut
        Spacer(Modifier.height(12.dp))
        Masthead(issueNumber = info.issueNumber, theme = info.theme, dateIso = info.releaseDate, showSprocket = true)
        Spacer(Modifier.height(44.dp))

        if (info.title == null) {
            Kicker("Next Issue")
            Spacer(Modifier.height(10.dp))
            Text(
                "No set this week — the projector is dark. Check back soon.",
                style = MaterialTheme.matchCutType.standfirst,
                color = colors.textSecondary,
            )
            return@EditorialScreen
        }

        Kicker("This Week")
        Spacer(Modifier.height(12.dp))
        Text(info.title, style = MaterialTheme.matchCutType.title, color = colors.textPrimary)
        info.theme?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                themeStandfirst(it),
                style = MaterialTheme.matchCutType.standfirst,
                color = colors.textSecondary,
            )
        }

        Spacer(Modifier.height(24.dp))
        HairlineRule()
        Spacer(Modifier.height(14.dp))
        Text(metaLine(info), style = MaterialTheme.matchCutType.label, color = colors.textSecondary)
        Spacer(Modifier.height(32.dp))

        when {
            info.alreadyPlayedScore != null -> {
                Text(
                    "You scored ${info.alreadyPlayedScore} this week.",
                    style = MaterialTheme.matchCutType.body,
                    color = colors.correct,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Come back for the next drop.",
                    style = MaterialTheme.matchCutType.standfirst,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(24.dp))
                EditorialButton("See the standings", onClick = onLeaderboard, filled = false, modifier = Modifier.fillMaxWidth())
            }

            info.canPlay -> {
                EditorialButton("Begin this week", onClick = onPlay, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                QuietAction("Standings", onClick = onLeaderboard, modifier = Modifier.fillMaxWidth())
            }

            else -> Text(
                "This week's set has closed.",
                style = MaterialTheme.matchCutType.body,
                color = colors.textSecondary,
            )
        }

        // The gentle competitive nudge — only when a real placement is known (never faked).
        info.standing?.let {
            Spacer(Modifier.height(20.dp))
            Text(
                "Standings · ${ordinal(it)}",
                style = MaterialTheme.matchCutType.label,
                color = colors.textRecede,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The theme presented as a quiet italic standfirst, e.g. `film-noir` → "Film-noir." */
private fun themeStandfirst(theme: String): String {
    val pretty = theme.replace('_', '-').replaceFirstChar { it.uppercase() }
    return "$pretty."
}

/** `10 QUESTIONS   ·   CLOSES 12 JUN` (or `· CLOSED` once the window is past). */
private fun metaLine(info: HomeInfo): String {
    val count = "${info.questionCount} QUESTION${if (info.questionCount == 1) "" else "S"}"
    val window = when {
        info.closesDate == null -> null
        info.isOpen -> "CLOSES ${shortDate(info.closesDate)}"
        else -> "CLOSED"
    }
    return listOfNotNull(count, window).joinToString("   ·   ")
}
