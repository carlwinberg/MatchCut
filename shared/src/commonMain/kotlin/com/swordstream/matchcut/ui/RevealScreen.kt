package com.swordstream.matchcut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.MatchCutTheme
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
    /** The option the player picked — shown on a wrong reveal so the miss registers (MCG-165). */
    val chosenTitle: String,
    val isCorrect: Boolean,
    val streak: Int,
    val explanation: String,
    val source: String,
    val entityCaption: String?,
    /** Position in the issue, 1-based — drives the sprocket progress bar (MCG-162). */
    val questionIndex: Int,
    val questionCount: Int,
    /** Issue meta echoed on the verdict plate, matching Home/Standings. */
    val issueNumber: Int?,
    val theme: String?,
)

/**
 * The reveal (MCG-162) — and itself a *match cut*: a dark **verdict plate** (the tail of
 * the auditorium) sitting over the cream **lit page** where the authored "why" is read.
 * The cross-dissolve from the question is driven by [MatchCutApp]; this composite is its
 * destination.
 *
 * The plate carries a sprocket **progress bar** (one cell per question, the just-answered
 * cell in vermilion), the issue meta, and a calm verdict: a sage `✓ CORRECT` or an
 * equally-weighted cream `× INCORRECT` — definite, never red. A two-column block names the
 * call: on a miss, the struck pick vs. the answer; on a hit, your call and the streak. The
 * running ✓/× tally no longer rides the reveal (it lives on Standings).
 *
 * The lit page then reads as a magazine page: a Fraunces "Why it's …" headline, Newsreader
 * prose opening on a raised vermilion initial, a hairline and a small-caps source credit,
 * and the "Next" outline pinned to the foot. Fully offline.
 */
@Composable
fun RevealScreen(reveal: Reveal, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        // ----- Dark verdict plate (the auditorium's tail) — sizes to its content. -----
        MatchCutTheme(MatchCutSurface.Auditorium) {
            val c = MaterialTheme.matchCut
            val t = MaterialTheme.matchCutType
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(c.ground)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    )
                    .padding(horizontal = 24.dp)
                    .padding(top = 20.dp, bottom = 22.dp),
            ) {
                SprocketProgress(current = reveal.questionIndex - 1, count = reveal.questionCount)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Text(
                        "QUESTION ${reveal.questionIndex} OF ${reveal.questionCount}",
                        style = t.label,
                        color = c.textRecede,
                    )
                    Spacer(Modifier.width(12.dp))
                    // Weighted + end-aligned so a long theme wraps under itself, never into
                    // the left label.
                    Text(
                        revealMeta(reveal.issueNumber, reveal.theme),
                        style = t.label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }
                Spacer(Modifier.height(20.dp))

                // Verdict row — the tally was removed, so this stays left-aligned.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val verdictColor = if (reveal.isCorrect) c.correct else c.textPrimary
                    Text(if (reveal.isCorrect) "✓" else "×", style = t.title, color = verdictColor)
                    Spacer(Modifier.width(12.dp))
                    Text(if (reveal.isCorrect) "CORRECT" else "INCORRECT", style = t.kicker, color = verdictColor)
                }
                Spacer(Modifier.height(18.dp))
                HairlineRule()
                Spacer(Modifier.height(14.dp))

                // Two-column detail: name the call (and, on a hit, the streak).
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        if (reveal.isCorrect) {
                            DetailLabel("Your call", c.textRecede)
                            DetailValue(reveal.correctTitle, c.textPrimary)
                        } else {
                            DetailLabel("You said", c.textRecede)
                            DetailValue(reveal.chosenTitle, c.textRecede, struck = true)
                        }
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .drawBehind { drawRect(c.rule, size = Size(1.dp.toPx(), size.height)) }
                            .padding(start = 14.dp),
                    ) {
                        when {
                            !reveal.isCorrect -> {
                                DetailLabel("The answer", c.textSecondary)
                                DetailValue(reveal.correctTitle, c.textPrimary)
                            }
                            // Mirror the app's "STREAK n only when n>1" rule.
                            reveal.streak > 1 -> {
                                DetailLabel("On a streak", c.correct)
                                DetailValue("${reveal.streak} in a row", c.correct)
                            }
                        }
                    }
                }
            }
        }

        // ----- Cream lit page (the destination) — fills the rest of the screen. -----
        Box(Modifier.fillMaxWidth().weight(1f)) {
            MatchCutTheme(MatchCutSurface.Page) {
                val c = MaterialTheme.matchCut
                val t = MaterialTheme.matchCutType
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(c.ground)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                        )
                        .padding(horizontal = 24.dp)
                        .padding(top = 22.dp, bottom = 26.dp),
                ) {
                    // Headline + prose scroll when long; the footer below stays pinned so
                    // "Next" is always reachable (MCG-180). Short reveals keep the old look:
                    // the weighted area fills the gap and the footer sits at the foot.
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text("Why it's ${reveal.correctTitle}", style = t.revealHeadline, color = c.textPrimary)
                        Spacer(Modifier.height(14.dp))
                        Text(raisedInitial(reveal.explanation.trim()), style = t.body, color = c.textPrimary)
                        Spacer(Modifier.height(20.dp))
                    }

                    HairlineRule()
                    Spacer(Modifier.height(12.dp))
                    Kicker("Source")
                    Spacer(Modifier.height(5.dp))
                    Text(reveal.source, style = t.credit, color = c.textSecondary)
                    reveal.entityCaption?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = t.credit, color = c.textRecede)
                    }
                    Spacer(Modifier.height(16.dp))
                    EditorialButton("Next", onClick = onNext, filled = false, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/** A detail-block column label — letterspaced caps, on the dark plate. */
@Composable
private fun DetailLabel(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text.uppercase(), style = MaterialTheme.matchCutType.label, color = color)
    Spacer(Modifier.height(4.dp))
}

/** A detail-block column value — Newsreader; [struck] for the wrong pick. */
@Composable
private fun DetailValue(text: String, color: androidx.compose.ui.graphics.Color, struck: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.matchCutType.body,
        color = color,
        textDecoration = if (struck) TextDecoration.LineThrough else null,
    )
}

/** Builds `NO. 23 · FILM-NOIR` for the plate, the issue number in [spot], the rest receding. */
@Composable
private fun revealMeta(issueNumber: Int?, theme: String?): AnnotatedString {
    val colors = MaterialTheme.matchCut
    return buildAnnotatedString {
        var wrote = false
        issueNumber?.let {
            withStyle(SpanStyle(color = colors.spot)) { append("NO. $it") }
            wrote = true
        }
        theme?.let {
            if (wrote) withStyle(SpanStyle(color = colors.textRecede)) { append("   ·   ") }
            withStyle(SpanStyle(color = colors.textRecede)) { append(it.replace('_', '-').uppercase()) }
        }
    }
}

/**
 * Opens [text] on a raised initial: the first glyph is set large in Fraunces vermilion,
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
