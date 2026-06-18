package com.swordstream.matchcut.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * "Tungsten & Paper" colour tokens (MCG-158 / MCG-159).
 *
 * Two surfaces, and the move between them is a literal *match cut*:
 *  - the **Auditorium** — warm projection-booth dark; you answer in the dark.
 *  - the **Page** — warm magazine stock; the authored "why" you read once the lights
 *    come up.
 *
 * A single spot ink — tungsten/brass — carries the live-week marker, links, focus and
 * the issue number, used sparingly like a periodical's second colour, never a flood
 * fill. Correctness is a calm celadon (a sage, not a green light); wrong/unselected
 * recede to ash — never red.
 *
 * Values are the warmth-pass-locked set from MCG-158: the ground reads *lamplit*, not
 * black. Nothing here is referenced by hex outside this file — components read the
 * semantic [MatchCutColors] only.
 */
internal object Tokens {
    // Auditorium ground — lamplit espresso, not neutral black.
    val Ink = Color(0xFF1E1812)
    val InkRaised = Color(0xFF2A2118)
    val InkRule = Color(0xFF3C2F20)

    // Page ground — warm magazine stock (unchanged through the warmth pass).
    val Paper = Color(0xFFF3EDE1)
    val PaperRaised = Color(0xFFECE4D4)
    val PaperRule = Color(0xFFD8CFBC)

    // Spot ink. Tungsten is the canonical brass; on the dark auditorium it sings.
    val Tungsten = Color(0xFFC49A4A)
    val TungstenLight = Color(0xFFD6A24E) // brighter brass — issue number, returning line

    // On the cream Page the same brass at full value is too light to read (it clears
    // neither AA nor AA-large on Paper), so the page spot is the brand brass deepened
    // to stay legible for the drop cap and small-caps credit accents. Flagging, not
    // silently diverging (page 33128450 wins): raise if the deepened paper brass reads
    // wrong against the masthead treatment.
    val TungstenOnPaper = Color(0xFF8A6A23)
    val TungstenOnPaperLight = Color(0xFFA6802F)

    // Calm correctness — a sage, never a buzzer green. Deepened on Paper for contrast.
    val Celadon = Color(0xFF7E9B7A)
    val CeladonOnPaper = Color(0xFF54724E)

    // Text on Ink.
    val OnInk = Color(0xFFF4EEE2)
    val OnInkSecondary = Color(0xFFD2C7B0) // parchment
    val Ash = Color(0xFF9A8E78) // wrong / unselected recede on Ink

    // Text on Paper.
    val OnPaper = Color(0xFF241D15)
    val OnPaperSecondary = Color(0xFF5C5446)
    val AshOnPaper = Color(0xFF8C8270) // wrong / unselected recede on Paper
}

/**
 * The semantic palette a screen reads. Resolved per [MatchCutSurface] so the same
 * component renders correctly in the Auditorium or on the Page without knowing which.
 */
@Immutable
data class MatchCutColors(
    /** Page/auditorium background. */
    val ground: Color,
    /** A quiet raised surface (panels, the option a player has tapped). */
    val raised: Color,
    /** Hairline rule — structure is carried by rules, not heavy cards. */
    val rule: Color,
    /** Primary reading colour. */
    val textPrimary: Color,
    /** Standfirsts, meta lines, kickers. */
    val textSecondary: Color,
    /** Dimmed / unselected / wrong — recedes, never red. */
    val textRecede: Color,
    /** Tungsten spot — links, focus, issue number, the filled primary CTA. */
    val spot: Color,
    /** Brighter brass for small warm accents (issue number, returning line). */
    val spotLight: Color,
    /** Calm correctness signal. */
    val correct: Color,
    /** Reading colour on top of a filled [spot] surface. */
    val onSpot: Color,
    /** True for the Auditorium (dark) surface. */
    val isDark: Boolean,
)

/** The Auditorium (Ink) palette — play, home and standings answer in the dark. */
internal val AuditoriumColors = MatchCutColors(
    ground = Tokens.Ink,
    raised = Tokens.InkRaised,
    rule = Tokens.InkRule,
    textPrimary = Tokens.OnInk,
    textSecondary = Tokens.OnInkSecondary,
    textRecede = Tokens.Ash,
    spot = Tokens.Tungsten,
    spotLight = Tokens.TungstenLight,
    correct = Tokens.Celadon,
    onSpot = Tokens.Ink,
    isDark = true,
)

/** The Page (Paper) palette — the lit page where the authored "why" is read. */
internal val PageColors = MatchCutColors(
    ground = Tokens.Paper,
    raised = Tokens.PaperRaised,
    rule = Tokens.PaperRule,
    textPrimary = Tokens.OnPaper,
    textSecondary = Tokens.OnPaperSecondary,
    textRecede = Tokens.AshOnPaper,
    spot = Tokens.TungstenOnPaper,
    spotLight = Tokens.TungstenOnPaperLight,
    correct = Tokens.CeladonOnPaper,
    onSpot = Tokens.Paper,
    isDark = false,
)
