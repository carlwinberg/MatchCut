package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType

/** One leaderboard standing. [displayName] is the player's chosen name (MCG-91), or
 *  null to fall back to the [handle]. [handle] stays the stable identity for "you". */
data class LeaderboardRow(
    val rank: Int,
    val handle: String,
    val score: Int,
    val isYou: Boolean,
    val displayName: String? = null,
) {
    /** What to show for this row: the chosen name, or the handle if none is set. */
    val label: String get() = displayName ?: handle
}

/**
 * Source of leaderboard standings. The stub ships sample rows; [ApiLeaderboardSource]
 * (MCG-61) reads the real score API behind this same interface. Suspending because
 * the real source is networked (the only networked moment besides submission).
 */
interface LeaderboardSource {
    suspend fun standings(yourHandle: String, yourScore: Int): List<LeaderboardRow>
}

/** Sample standings so the surface is demoable before identity lands (MCG-10). */
class SampleLeaderboardSource : LeaderboardSource {
    private val others = listOf(
        "noirhound" to 3, "venetianblind" to 3, "wilder_stan" to 2,
        "dietrichson" to 2, "neon_alley" to 2, "phyllis" to 1, "gumshoe" to 1,
    )

    override suspend fun standings(yourHandle: String, yourScore: Int): List<LeaderboardRow> {
        data class Entry(val handle: String, val score: Int, val isYou: Boolean)
        val all = others.map { Entry(it.first, it.second, false) } + Entry(yourHandle, yourScore, true)
        // ties broken in your favour so a fresh run sits at the top of its band
        return all.sortedWith(compareByDescending<Entry> { it.score }.thenByDescending { it.isYou })
            .mapIndexed { i, e -> LeaderboardRow(i + 1, e.handle, e.score, e.isYou) }
    }
}

/**
 * Real leaderboard source (MCG-61): reads `GET /leaderboard` via [ScoreApiClient]
 * and maps the LeaderboardPage to rows, marking the caller's own row and appending
 * "you" if outside the top-N. Returns an empty board on any failure — never throws.
 */
class ApiLeaderboardSource(
    private val client: com.swordstream.matchcut.data.ScoreApiClient,
    private val packId: String,
    private val packVersion: Int,
) : LeaderboardSource {
    override suspend fun standings(yourHandle: String, yourScore: Int): List<LeaderboardRow> {
        val page = client.leaderboard(packId, packVersion) ?: return emptyList()
        val rows = page.top.map {
            LeaderboardRow(it.rank, it.handle, it.score, isYou = it.handle == yourHandle, displayName = it.displayName)
        }
        val you = page.you
        return if (you != null && rows.none { it.isYou }) {
            rows + LeaderboardRow(you.rank, you.handle, you.score, isYou = true, displayName = you.displayName)
        } else {
            rows
        }
    }
}

/**
 * The standings / your-rank surface as the week's **results page** (MCG-163). Auditorium
 * surface: the masthead device + issue line, then a rule-separated listings table — no
 * zebra cards. Rank in Fraunces oldstyle numerals, the device-derived pseudonymous handle
 * (MCG-10; shown, not entered) in Newsreader, score in Inter tabular numerals. The
 * player's own row is marked with a tungsten left-rule and a `YOU` tag (not a fill); while
 * the score is provisional (local, pre server-confirm per MCG-39) it carries a quiet tag.
 * This is the one networked read surface — play and reveal stay offline.
 */
@Composable
fun LeaderboardScreen(
    weekTitle: String,
    issueNumber: Int?,
    theme: String?,
    dateIso: String?,
    closesDate: String?,
    isOpen: Boolean,
    handle: String,
    provisional: Boolean,
    rows: List<LeaderboardRow>,
    onBack: () -> Unit,
    chosenName: String? = null,
    onEditName: (currentName: String?) -> Unit = {},
) {
    EditorialScreen(MatchCutSurface.Auditorium) {
        val colors = MaterialTheme.matchCut
        val type = MaterialTheme.matchCutType
        // The known/just-set name is the source of truth (MCG-164): it shows even before
        // the player has a row in the standings; fall back to the row's name, then handle.
        val myName = chosenName ?: rows.firstOrNull { it.isYou }?.displayName

        Spacer(Modifier.height(12.dp))
        Masthead(issueNumber = issueNumber, theme = theme, dateIso = dateIso)
        Spacer(Modifier.height(36.dp))

        Kicker("Standings")
        Spacer(Modifier.height(8.dp))
        Text(weekTitle, style = type.title, color = colors.textPrimary)
        Spacer(Modifier.height(10.dp))
        Text(
            windowLine(isOpen, closesDate),
            style = type.label,
            color = if (isOpen) colors.spotLight else colors.textRecede,
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Playing as ${myName ?: handle}", style = type.credit, color = colors.textSecondary)
            QuietAction(if (myName == null) "Set name" else "Edit name", onClick = { onEditName(myName) })
        }
        Spacer(Modifier.height(8.dp))
        HairlineRule()

        rows.forEach { row ->
            // Prefer the known chosen name for the player's own row, so it matches the
            // "Playing as …" line even when the server row's display_name lags (MCG-164).
            RowItem(row, provisional, label = if (row.isYou) myName ?: row.label else row.label)
            HairlineRule()
        }

        Spacer(Modifier.height(20.dp))
        EditorialButton("Back to play", onClick = onBack, filled = false, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}

/** `OPEN · CLOSES 12 JUN` while the window is live, else `CLOSED` for an archived week. */
private fun windowLine(isOpen: Boolean, closesDate: String?): String = when {
    isOpen && closesDate != null -> "OPEN   ·   CLOSES ${shortDate(closesDate)}"
    isOpen -> "OPEN"
    else -> "CLOSED"
}

@Composable
private fun RowItem(row: LeaderboardRow, provisional: Boolean, label: String = row.label) {
    val colors = MaterialTheme.matchCut
    val type = MaterialTheme.matchCutType
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // The player's own row carries a tungsten left-rule, not a fill.
            .drawBehind { if (row.isYou) drawRect(colors.spot, size = Size(2.dp.toPx(), size.height)) }
            .padding(start = if (row.isYou) 14.dp else 0.dp)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${row.rank}",
            modifier = Modifier.width(36.dp),
            style = type.numeral,
            color = if (row.isYou) colors.spot else colors.textSecondary,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = type.body, color = colors.textPrimary)
            if (row.isYou) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("YOU", style = type.label, color = colors.spot)
                    if (provisional) {
                        Spacer(Modifier.width(10.dp))
                        Text("provisional", style = type.label, color = colors.textRecede)
                    }
                }
            }
        }
        Text("${row.score}", style = type.figure, color = colors.textPrimary)
    }
}
