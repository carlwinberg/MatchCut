package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
 * Leaderboard / your-rank surface (MCG-43). Your row is highlighted; while your
 * score is provisional (local, not yet server-confirmed per MCG-39) it carries a
 * "provisional" tag. The handle is the device-derived pseudonym (MCG-10) — shown,
 * not entered: there is no sign-in and no chosen nickname.
 */
@Composable
fun LeaderboardScreen(
    weekTitle: String,
    handle: String,
    provisional: Boolean,
    rows: List<LeaderboardRow>,
    onBack: () -> Unit,
    onEditName: (currentName: String?) -> Unit = {},
) {
    val myName = rows.firstOrNull { it.isYou }?.displayName
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        ) {
            Spacer(Modifier.height(16.dp))
            Text("This week", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(weekTitle, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Playing as ${myName ?: handle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { onEditName(myName) }) {
                    Text(if (myName == null) "Set name" else "Edit name")
                }
            }
            Spacer(Modifier.height(12.dp))

            rows.forEach { row ->
                RowItem(row, provisional)
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onBack) { Text("Back to play") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun RowItem(row: LeaderboardRow, provisional: Boolean) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (row.isYou) CalmCorrect.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${row.rank}", modifier = Modifier.width(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
            Text(
                if (row.isYou) "${row.label} (you)" else row.label,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = if (row.isYou) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (row.isYou && provisional) {
                Text("provisional", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(10.dp))
            }
            Text("${row.score}", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        }
    }
}
