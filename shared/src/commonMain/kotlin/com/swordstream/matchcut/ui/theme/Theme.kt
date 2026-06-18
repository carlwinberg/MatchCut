package com.swordstream.matchcut.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The two surfaces of the "Tungsten & Paper" design (MCG-158). A screen declares which
 * one it lives on; the move from [Auditorium] to [Page] on the reveal is the brand's
 * own *match cut*.
 */
enum class MatchCutSurface { Auditorium, Page }

private val LocalMatchCutColors = staticCompositionLocalOf<MatchCutColors> {
    error("MatchCutTheme not applied")
}
private val LocalMatchCutType = staticCompositionLocalOf<MatchCutType> {
    error("MatchCutTheme not applied")
}

/** The semantic "Tungsten & Paper" palette for the current surface. */
val MaterialTheme.matchCut: MatchCutColors
    @Composable @ReadOnlyComposable get() = LocalMatchCutColors.current

/** The editorial type scale. */
val MaterialTheme.matchCutType: MatchCutType
    @Composable @ReadOnlyComposable get() = LocalMatchCutType.current

/**
 * Applies the theme for a given [surface]. Installs the semantic [MatchCutColors] and
 * the [MatchCutType] scale, and maps both onto the underlying Material 3 [MaterialTheme]
 * so stray M3 components (buttons, fields) pick up the right ground, spot and text
 * colours. Components should read [MaterialTheme.matchCut] / [MaterialTheme.matchCutType]
 * rather than the M3 roles directly.
 */
@Composable
fun MatchCutTheme(
    surface: MatchCutSurface = MatchCutSurface.Auditorium,
    content: @Composable () -> Unit,
) {
    val colors = if (surface == MatchCutSurface.Auditorium) AuditoriumColors else PageColors
    val type = rememberMatchCutType()

    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.spot,
            onPrimary = colors.onSpot,
            secondary = colors.spotLight,
            tertiary = colors.correct,
            background = colors.ground,
            onBackground = colors.textPrimary,
            surface = colors.ground,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.raised,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.rule,
            outlineVariant = colors.rule,
            error = colors.textRecede, // wrong recedes — there is no red in this design
        )
    } else {
        lightColorScheme(
            primary = colors.spot,
            onPrimary = colors.onSpot,
            secondary = colors.spotLight,
            tertiary = colors.correct,
            background = colors.ground,
            onBackground = colors.textPrimary,
            surface = colors.ground,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.raised,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.rule,
            outlineVariant = colors.rule,
            error = colors.textRecede,
        )
    }

    // Map the editorial scale onto the M3 slots stray components reach for.
    val typography = Typography(
        displaySmall = type.title,
        headlineMedium = type.revealHeadline,
        headlineSmall = type.title,
        titleMedium = type.label,
        bodyLarge = type.body,
        bodyMedium = type.body,
        labelLarge = type.label,
        labelMedium = type.label,
        labelSmall = type.credit,
    )

    CompositionLocalProvider(
        LocalMatchCutColors provides colors,
        LocalMatchCutType provides type,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
