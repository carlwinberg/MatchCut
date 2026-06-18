package com.swordstream.matchcut.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType

/**
 * What the lit page needs to render the authored "why" (MCG-162). The chosen/correct
 * ids drive the calm correctness line; [correctTitle] frames the headline; [source] is
 * the authored YAML `source:` credit; [entityCaption] is the optional type-only TMDB
 * fact caption ("title · year") — decoration, nothing load-bearing. Null until answered.
 */
data class Reveal(
    val chosenOptionId: String,
    val correctOptionId: String,
    val correctTitle: String,
    val isCorrect: Boolean,
    val streak: Int,
    val explanation: String,
    val source: String,
    val entityCaption: String?,
)

/**
 * The reveal — *the lit page* (MCG-162), the emotional core of the brief. Page (Paper)
 * surface; the move here from the dark auditorium is the brand's own match cut (the
 * cross-dissolve is driven by [MatchCutApp]). Correctness is calm — a small celadon tick
 * and a caps `CORRECT · STREAK n`, or a quiet "Not this time"; never red. The authored
 * explanation reads as a magazine page: a Fraunces "Why it's …" headline, Newsreader
 * prose opening on a raised tungsten initial, then a hairline rule and a small-caps
 * source credit. Fully offline.
 */
@Composable
fun RevealScreen(reveal: Reveal, onNext: () -> Unit) {
    EditorialScreen(MatchCutSurface.Page) {
        val colors = MaterialTheme.matchCut
        val type = MaterialTheme.matchCutType

        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (reveal.isCorrect) {
                Text("✓", style = type.figure, color = colors.correct)
                Spacer(Modifier.width(10.dp))
                val streakSuffix = if (reveal.streak > 1) "   ·   STREAK ${reveal.streak}" else ""
                Text("CORRECT$streakSuffix", style = type.label, color = colors.correct)
            } else {
                Text("Not this time", style = type.label, color = colors.textRecede)
            }
        }
        Spacer(Modifier.height(20.dp))

        Text(
            "Why it's ${reveal.correctTitle}",
            style = type.revealHeadline,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(16.dp))

        Text(raisedInitial(reveal.explanation.trim()), style = type.body, color = colors.textPrimary)

        Spacer(Modifier.height(28.dp))
        HairlineRule()
        Spacer(Modifier.height(12.dp))
        Kicker("Source")
        Spacer(Modifier.height(4.dp))
        Text(reveal.source, style = type.credit, color = colors.textSecondary)
        reveal.entityCaption?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = type.credit, color = colors.textRecede)
        }

        Spacer(Modifier.height(28.dp))
        EditorialButton("Next", onClick = onNext, filled = false, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Opens [text] on a raised initial: the first glyph is set large in Fraunces tungsten,
 * the rest in the surrounding prose style. A versal, not a true sunk drop cap (Compose
 * has no text-wrap-around) — the periodical opening the design page calls for.
 */
@Composable
private fun raisedInitial(text: String) = buildAnnotatedString {
    val colors = MaterialTheme.matchCut
    val display = MaterialTheme.matchCutType.dropCap
    if (text.isEmpty()) return@buildAnnotatedString
    withStyle(
        SpanStyle(
            fontFamily = display.fontFamily,
            fontWeight = FontWeight.Black,
            fontSize = 40.sp,
            color = colors.spot,
        ),
    ) { append(text.first()) }
    append(text.drop(1))
}
