package com.swordstream.matchcut.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * "Splice" colour tokens (MCG-166 — refresh of the MCG-158 / MCG-159 "Tungsten & Paper" set).
 *
 * Two surfaces, and the move between them is a literal *match cut*:
 *  - the **Auditorium** — warm projection-booth dark; you answer in the dark.
 *  - the **Page** — warm magazine stock; the authored "why" you read once the lights
 *    come up.
 *
 * A single spot ink — now an **electric vermilion** — carries the live-week marker, links,
 * focus, the issue number and the brand "splice" cut, used sparingly like a periodical's
 * second colour, never a flood fill (the one solid plate per screen is the primary CTA).
 * Correctness stays a calm sage (a sage, not a green light); wrong/unselected recede to ash
 * — never red. The token field names keep their `Tungsten*` heritage; only the values moved.
 *
 * The ground reads *lamplit*, not black. Nothing here is referenced by hex outside this file
 * — components read the semantic [MatchCutColors] only.
 */
internal object Tokens {
    // Auditorium ground — lamplit espresso, not neutral black.
    val Ink = Color(0xFF161310)
    val InkRaised = Color(0xFF242019)
    val InkRule = Color(0xFF383229)

    // Page ground — warm magazine stock.
    val Paper = Color(0xFFF1ECE2)
    val PaperRaised = Color(0xFFE9E1D2)
    val PaperRule = Color(0xFFD6CDBE)

    // Spot ink. Electric vermilion; on the dark auditorium it sings.
    val Tungsten = Color(0xFFF0512E)
    val TungstenLight = Color(0xFFFF6A45) // brighter vermilion — issue number, returning line

    // On the cream Page the full-value vermilion is deepened so it clears AA-large on
    // Paper for the reveal drop cap, the "Next" outline and small-caps credit accents —
    // more latitude than the old brass had, but still a *spot*, never a flood fill.
    val TungstenOnPaper = Color(0xFFC63E20)
    val TungstenOnPaperLight = Color(0xFFD44E2E)

    // Calm correctness — a sage, never a buzzer green. Deepened on Paper for contrast.
    val Celadon = Color(0xFF86A06B)
    val CeladonOnPaper = Color(0xFF4E6B3E)

    // Text on Ink.
    val OnInk = Color(0xFFF2ECE0)
    val OnInkSecondary = Color(0xFFC9C0AF) // parchment
    val Ash = Color(0xFF8A8273) // wrong / unselected recede on Ink

    // Text on Paper.
    val OnPaper = Color(0xFF1A1714)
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
