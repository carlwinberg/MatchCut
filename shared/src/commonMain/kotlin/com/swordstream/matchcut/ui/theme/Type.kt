package com.swordstream.matchcut.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.swordstream.matchcut.ui.theme.generated.Res
import com.swordstream.matchcut.ui.theme.generated.fraunces_black
import com.swordstream.matchcut.ui.theme.generated.fraunces_semibold
import com.swordstream.matchcut.ui.theme.generated.inter_medium
import com.swordstream.matchcut.ui.theme.generated.inter_regular
import com.swordstream.matchcut.ui.theme.generated.newsreader_italic
import com.swordstream.matchcut.ui.theme.generated.newsreader_medium
import com.swordstream.matchcut.ui.theme.generated.newsreader_regular
import org.jetbrains.compose.resources.Font

/**
 * Three voices, one system (MCG-159), so the player and authoring surfaces "rhyme".
 * All three are bundled SIL OFL families (licences under composeResources/files/).
 *
 *  - **Fraunces** (display, optical/high-contrast): wordmark, weekly masthead, the
 *    "Why it's…" reveal headline, the reveal drop cap, oldstyle option letters + ranks.
 *  - **Newsreader** (prose, screen-built editorial serif): prompts and the authored
 *    "why" — this *is* the serif reveal the design page mandates.
 *  - **Inter** (editorial chrome): kickers, theme tags, credit lines, tabular numerals;
 *    set small, letterspaced, often caps.
 */
@Composable
fun matchCutFonts(): MatchCutFonts {
    val fraunces = FontFamily(
        Font(Res.font.fraunces_semibold, FontWeight.SemiBold),
        Font(Res.font.fraunces_black, FontWeight.Black),
    )
    val newsreader = FontFamily(
        Font(Res.font.newsreader_regular, FontWeight.Normal),
        Font(Res.font.newsreader_medium, FontWeight.Medium),
        Font(Res.font.newsreader_italic, FontWeight.Normal, FontStyle.Italic),
    )
    val inter = FontFamily(
        Font(Res.font.inter_regular, FontWeight.Normal),
        Font(Res.font.inter_medium, FontWeight.Medium),
    )
    return MatchCutFonts(fraunces, newsreader, inter)
}

/** The three resolved families. */
@Immutable
data class MatchCutFonts(
    val display: FontFamily,
    val prose: FontFamily,
    val chrome: FontFamily,
)

/** Tabular figures — align scores and timers in columns (Inter `tnum`). */
private const val TABULAR = "\"tnum\" 1"

/** Oldstyle figures — periodical ranks and option letters that sit in the text (Fraunces `onum`). */
private const val OLDSTYLE = "\"onum\" 1"

/**
 * The editorial type scale. Built from [MatchCutFonts] so every style names a concrete
 * bundled family; components read these, never raw `FontFamily`/`sp`.
 */
@Immutable
data class MatchCutType(
    /** "Match Cut" — the masthead wordmark. */
    val wordmark: TextStyle,
    /** A pack title set as a periodical headline. */
    val title: TextStyle,
    /** The "Why it's…" reveal headline. */
    val revealHeadline: TextStyle,
    /** The raised initial that opens the reveal prose. */
    val dropCap: TextStyle,
    /** Oldstyle ranks / option letters that live in the running text. */
    val numeral: TextStyle,
    /** Question prompt — magazine body copy. */
    val prompt: TextStyle,
    /** The authored explanation, option text, leaderboard handles. */
    val body: TextStyle,
    /** A one-line serif standfirst, italic. */
    val standfirst: TextStyle,
    /** Letterspaced caps kicker — "THIS WEEK", section labels. */
    val kicker: TextStyle,
    /** The issue / meta line and other small caps chrome. */
    val label: TextStyle,
    /** Small-caps source credit line. */
    val credit: TextStyle,
    /** Tabular score / timer figures. */
    val figure: TextStyle,
)

@Composable
fun rememberMatchCutType(fonts: MatchCutFonts = matchCutFonts()): MatchCutType = MatchCutType(
    wordmark = TextStyle(
        fontFamily = fonts.display, fontWeight = FontWeight.Black,
        fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.015).em,
    ),
    title = TextStyle(
        fontFamily = fonts.display, fontWeight = FontWeight.Black,
        fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.01).em,
    ),
    revealHeadline = TextStyle(
        fontFamily = fonts.display, fontWeight = FontWeight.Black,
        fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.01).em,
    ),
    dropCap = TextStyle(
        fontFamily = fonts.display, fontWeight = FontWeight.Black,
        fontSize = 56.sp, lineHeight = 48.sp,
    ),
    numeral = TextStyle(
        fontFamily = fonts.display, fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp, lineHeight = 24.sp, fontFeatureSettings = OLDSTYLE,
    ),
    prompt = TextStyle(
        fontFamily = fonts.prose, fontWeight = FontWeight.Normal,
        fontSize = 21.sp, lineHeight = 30.sp,
    ),
    body = TextStyle(
        fontFamily = fonts.prose, fontWeight = FontWeight.Normal,
        fontSize = 18.sp, lineHeight = 28.sp,
    ),
    standfirst = TextStyle(
        fontFamily = fonts.prose, fontWeight = FontWeight.Normal, fontStyle = FontStyle.Italic,
        fontSize = 17.sp, lineHeight = 25.sp,
    ),
    kicker = TextStyle(
        fontFamily = fonts.chrome, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.18.em,
    ),
    label = TextStyle(
        fontFamily = fonts.chrome, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.12.em,
    ),
    credit = TextStyle(
        fontFamily = fonts.chrome, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 18.sp, letterSpacing = 0.08.em,
    ),
    figure = TextStyle(
        fontFamily = fonts.chrome, fontWeight = FontWeight.Medium,
        fontSize = 18.sp, lineHeight = 22.sp, fontFeatureSettings = TABULAR,
    ),
)
