package com.swordstream.matchcut.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

// Calm, low-contrast palette — quiet ink on paper, muted accents (MCG-40).
private val Ink = Color(0xFF221F33)
private val Paper = Color(0xFFF7F4FB)
private val Accent = Color(0xFF5B5474)
private val SurfaceVariant = Color(0xFFEDE8F4)
private val Correct = Color(0xFF3C6E47) // calm green, not a buzzer red

private val MatchCutColors = lightColorScheme(
    primary = Accent,
    onPrimary = Paper,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = Accent,
)

/** Quiet positive accent for the calm correctness signal. */
val CalmCorrect: Color = Correct

/** Serif style for the reveal "why" — visually rhymes the authoring surface (MCG-41). */
val RevealStyle = TextStyle(
    fontFamily = FontFamily.Serif,
    fontSize = 18.sp,
    lineHeight = 27.sp,
)

@Composable
fun MatchCutTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MatchCutColors, content = content)
}
