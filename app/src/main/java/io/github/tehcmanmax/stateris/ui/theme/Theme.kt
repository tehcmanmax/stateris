package io.github.tehcmanmax.stateris.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.github.tehcmanmax.stateris.domain.model.AccentPalette
import io.github.tehcmanmax.stateris.domain.model.AppThemeMode
import io.github.tehcmanmax.stateris.domain.model.DarkStyle

/** Small, consistent corner radii instead of large rounded cards. */
val StaterisShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

@Immutable
data class StaterisExtendedColors(
    val gain: Color,
    val gainBg: Color,
    val loss: Color,
    val lossBg: Color,
    val warning: Color,
    val warningBg: Color,
    /** Dividends, staking, airdrops and other income. */
    val income: Color,
    val cardBorder: Color,
    val textMuted: Color,
    val cyan: Color,
    /** Filled background for selected chips, tabs and segments. */
    val selectedBg: Color,
    /** Text/icon colour on [selectedBg]. */
    val onSelected: Color,
    val isDark: Boolean
)

val LocalStaterisColors = staticCompositionLocalOf {
    extendedColors(GraphiteSurfaces, AccentPalette.COBALT.scheme().dark, isDark = true)
}

private fun extendedColors(s: SurfacePalette, a: AccentTones, isDark: Boolean): StaterisExtendedColors {
    val gain = if (isDark) GainDark else GainLight
    val loss = if (isDark) LossDark else LossLight
    val warn = if (isDark) WarnDark else WarnLight
    val bgAlpha = if (isDark) 0.16f else 0.11f
    return StaterisExtendedColors(
        gain = gain,
        gainBg = gain.copy(alpha = bgAlpha),
        loss = loss,
        lossBg = loss.copy(alpha = bgAlpha),
        warning = warn,
        warningBg = warn.copy(alpha = bgAlpha),
        income = if (isDark) IncomeDark else IncomeLight,
        cardBorder = s.border,
        textMuted = s.textMuted,
        cyan = lerp(a.primary, s.textSecondary, 0.35f),
        selectedBg = a.container,
        onSelected = a.onContainer,
        isDark = isDark
    )
}

private fun colorScheme(s: SurfacePalette, a: AccentTones, isDark: Boolean): ColorScheme {
    val secondary = lerp(a.primary, s.textSecondary, 0.35f)
    val tertiary = lerp(a.primary, s.textSecondary, 0.6f)
    val secondaryContainer = lerp(s.surfaceHigh, a.primary, if (isDark) 0.16f else 0.12f)
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = a.primary,
        onPrimary = a.onPrimary,
        primaryContainer = a.container,
        onPrimaryContainer = a.onContainer,
        inversePrimary = a.container,
        secondary = secondary,
        onSecondary = a.onPrimary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = s.textPrimary,
        tertiary = tertiary,
        onTertiary = a.onPrimary,
        tertiaryContainer = secondaryContainer,
        onTertiaryContainer = s.textPrimary,
        background = s.background,
        onBackground = s.textPrimary,
        surface = s.surface,
        onSurface = s.textPrimary,
        surfaceVariant = s.surfaceHigh,
        onSurfaceVariant = s.textSecondary,
        surfaceTint = Color.Transparent,
        surfaceBright = s.surfaceHighest,
        surfaceDim = s.background,
        surfaceContainerLowest = s.background,
        surfaceContainerLow = s.surface,
        surfaceContainer = s.surface,
        surfaceContainerHigh = s.surfaceHigh,
        surfaceContainerHighest = s.surfaceHighest,
        inverseSurface = s.textPrimary,
        inverseOnSurface = s.background,
        outline = s.outline,
        outlineVariant = s.border,
        scrim = Color.Black,
        error = if (isDark) LossDark else LossLight,
        onError = if (isDark) Color(0xFF2D0503) else Color.White,
        errorContainer = (if (isDark) LossDark else LossLight).copy(alpha = 0.18f).compositeOn(s.surface),
        onErrorContainer = if (isDark) Color(0xFFFFDAD6) else Color(0xFF410002)
    )
}

private fun Color.compositeOn(bg: Color): Color = lerp(bg, this.copy(alpha = 1f), this.alpha)

@Composable
fun StaterisTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    accent: AccentPalette = AccentPalette.COBALT,
    darkStyle: DarkStyle = DarkStyle.GRAPHITE,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val (scheme, extended) = remember(useDark, accent, darkStyle) {
        val surfaces = if (useDark) darkStyle.surfaces() else LightSurfaces
        val tones = accent.scheme().let { if (useDark) it.dark else it.light }
        colorScheme(surfaces, tones, useDark) to extendedColors(surfaces, tones, useDark)
    }

    CompositionLocalProvider(LocalStaterisColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = StaterisTypography,
            shapes = StaterisShapes,
            content = content
        )
    }
}

object StaterisThemeTokens {
    val ext: StaterisExtendedColors
        @Composable get() = LocalStaterisColors.current
}
