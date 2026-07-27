package com.swordstream.matchcut.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordstream.matchcut.ui.theme.MatchCutSurface
import com.swordstream.matchcut.ui.theme.MatchCutTheme
import com.swordstream.matchcut.ui.theme.matchCut
import com.swordstream.matchcut.ui.theme.matchCutType

/**
 * A themed, full-bleed screen scaffold: paints the [surface] ground behind the system
 * bars, then insets a scrolling content column to the safe-drawing area (edge-to-edge
 * is the default on targetSdk 35). The single place screens get their ground + insets,
 * so individual screens carry only their own composition.
 */
@Composable
fun EditorialScreen(
    surface: MatchCutSurface,
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    MatchCutTheme(surface) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.matchCut.ground)) {
            Column(
                modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPadding),
                content = content,
            )
        }
    }
}

/**
 * The shared editorial vocabulary for the "Tungsten & Paper" surfaces (MCG-158):
 * the masthead device, hairline rules and letterspaced caps kickers. Structure is
 * carried by rules and type, not heavy cards, so these are the only "chrome" the
 * screens need. Everything reads the semantic theme — no raw hex or sp here.
 */

/** A true 1px hairline rule (defaults to the surface rule colour). */
@Composable
fun HairlineRule(modifier: Modifier = Modifier, color: Color = MaterialTheme.matchCut.rule) {
    Box(modifier.fillMaxWidth().height(1.dp).drawBehind { drawRect(color) })
}

/** A letterspaced caps kicker — "THIS WEEK", "STANDINGS". */
@Composable
fun Kicker(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.matchCut.textSecondary) {
    Text(text.uppercase(), modifier = modifier, style = MaterialTheme.matchCutType.kicker, color = color)
}

/**
 * The running right/wrong tally (MCG-165), so the score is never subtle: a celadon `✓ n`
 * beside a receding `× n` in tabular figures — calm, never red. Worn by both the play
 * header (mid-run standing) and the reveal (your standing the moment an answer lands).
 */
@Composable
fun ScoreTally(correct: Int, wrong: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.matchCut
    val type = MaterialTheme.matchCutType
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("✓ $correct", style = type.figure, color = colors.correct)
        Spacer(Modifier.width(14.dp))
        Text("× $wrong", style = type.figure, color = colors.textRecede)
    }
}

/** "Match Cut" — the periodical wordmark in Fraunces. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, color: Color = MaterialTheme.matchCut.textPrimary) {
    Text("Match Cut", modifier = modifier, style = MaterialTheme.matchCutType.wordmark, color = color)
}

/**
 * The brand **splice** — a vermilion bar sheared ~ -26°, the signature cut that runs
 * through the wordmark. Replaces the plain hairline beside the masthead wordmark. Drawn
 * as a parallelogram so the cut reads as a film splice, not a flat rule.
 */
@Composable
fun SpliceRule(modifier: Modifier = Modifier, thickness: Dp = 3.dp) {
    val spot = MaterialTheme.matchCut.spot
    Canvas(modifier.height(thickness * 4)) { // a little height for the shear
        val t = thickness.toPx()
        val skew = size.height // shear offset = full height ≈ -26°
        val path = Path().apply {
            moveTo(skew, size.height / 2 - t / 2)
            lineTo(size.width, size.height / 2 - t / 2)
            lineTo(size.width - skew, size.height / 2 + t / 2)
            lineTo(0f, size.height / 2 + t / 2)
            close()
        }
        drawPath(path, spot)
    }
}

/**
 * The **sprocket strip** — a row of film perforations that carries the issue meta on
 * Home. The first cell is the vermilion [spot]; the rest are the surface rule colour.
 */
@Composable
fun SprocketStrip(count: Int = 8, modifier: Modifier = Modifier) {
    val c = MaterialTheme.matchCut
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(count) { i ->
            Box(
                Modifier
                    .size(8.dp, 10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (i == 0) c.spot else c.rule),
            )
        }
    }
}

/**
 * The sprocket motif as a **progress bar** (MCG-162 reveal): one full-width perforation
 * per question in the issue. Cells left of [current] are completed (`textSecondary`), the
 * just-answered [current] cell is the vermilion `spot` — a positional "you are here", not
 * a correctness colour, so it is identical on correct and incorrect reveals — and cells to
 * its right are upcoming (`rule`).
 */
@Composable
fun SprocketProgress(current: Int, count: Int, modifier: Modifier = Modifier) {
    val c = MaterialTheme.matchCut
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(count) { i ->
            val color = when {
                i < current -> c.textSecondary
                i == current -> c.spot
                else -> c.rule
            }
            Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/**
 * The running masthead used by the Auditorium surfaces (home + standings): the
 * wordmark with the vermilion **splice** filling the width to its right, an optional
 * **sprocket strip** (home), then the issue line — `NO. 23 · FILM-NOIR · 5 JUN` — in
 * letterspaced Inter caps with the issue number picked out in vermilion.
 */
@Composable
fun Masthead(
    issueNumber: Int?,
    theme: String?,
    dateIso: String?,
    modifier: Modifier = Modifier,
    showSprocket: Boolean = false,
) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Wordmark()
            Spacer(Modifier.width(14.dp))
            // The splice fills the width to the wordmark's right, settled near its baseline.
            SpliceRule(Modifier.weight(1f).padding(bottom = 8.dp))
        }
        if (showSprocket) {
            Spacer(Modifier.height(12.dp))
            SprocketStrip()
        }
        Spacer(Modifier.height(12.dp))
        Text(issueLine(issueNumber, theme, dateIso), style = MaterialTheme.matchCutType.label)
    }
}

/** Builds `NO. 23 · FILM-NOIR · 5 JUN`, the issue number in [spot], the rest secondary. */
@Composable
private fun issueLine(issueNumber: Int?, theme: String?, dateIso: String?): AnnotatedString {
    val colors = MaterialTheme.matchCut
    val parts = buildList {
        issueNumber?.let { add("NO. $it" to true) }
        theme?.let { add(it.replace('_', '-').uppercase() to false) }
        dateIso?.let { add(shortDate(it) to false) }
    }
    return buildAnnotatedString {
        parts.forEachIndexed { i, (text, isIssue) ->
            if (i > 0) withStyle(SpanStyle(color = colors.textRecede)) { append("   ·   ") }
            withStyle(SpanStyle(color = if (isIssue) colors.spotLight else colors.textSecondary)) { append(text) }
        }
    }
}

/**
 * The editorial action. The primary weekly action is a **filled tungsten** plate (the
 * one solid spot of colour, per the warmth pass on MCG-158); secondary/continue actions
 * use a tungsten **outline**. The label is letterspaced Inter caps, near-rectangular —
 * a printer's plate, not a pill.
 */
@Composable
fun EditorialButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.matchCut
    val shape = RoundedCornerShape(3.dp)
    val content = if (filled) colors.onSpot else colors.spot
    Surface(
        shape = shape,
        color = if (filled) colors.spot else Color.Transparent,
        contentColor = content,
        modifier = modifier
            .then(if (filled) Modifier else Modifier.border(BorderStroke(1.dp, colors.spot), shape))
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Text(
            text.uppercase(),
            style = MaterialTheme.matchCutType.label,
            color = content,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 24.dp),
        )
    }
}

/** A quiet, ruleless caps action — "ARCHIVE", "STANDINGS" — that sits below the plate. */
@Composable
fun QuietAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.matchCutType.label,
        color = MaterialTheme.matchCut.textSecondary,
        textAlign = TextAlign.Center,
        // 14dp vertical padding + the label's 16dp line height clears Apple's 44pt HIG minimum tap target (MCG-206).
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp),
    )
}

private val MONTHS = arrayOf(
    "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
)

/** ISO `YYYY-MM-DD` → periodical short date, e.g. `5 JUN`. Returns the input if unparseable. */
fun shortDate(iso: String): String {
    if (iso.length < 10) return iso
    val month = iso.substring(5, 7).toIntOrNull() ?: return iso
    val day = iso.substring(8, 10).toIntOrNull() ?: return iso
    if (month !in 1..12) return iso
    return "$day ${MONTHS[month - 1]}"
}

/** 4 → `4TH`, 1 → `1ST` (caps, for the standings nudge). */
fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "TH" else when (n % 10) {
        1 -> "ST"; 2 -> "ND"; 3 -> "RD"; else -> "TH"
    }
    return "$n$suffix"
}

/** The periodical issue number, parsed from the ISO-week in a pack id (`…-w23` → 23). */
fun issueNumberFromPackId(packId: String): Int? =
    Regex("-w(\\d{1,2})").find(packId)?.groupValues?.get(1)?.toIntOrNull()
