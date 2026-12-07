package io.github.tehcmanmax.stateris.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.tehcmanmax.stateris.domain.model.AppThemeMode

/** Small, consistent corner radii instead of large rounded cards. */
val StaterisShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp)
)

@Immutable
data class StaterisExtendedColors(
    val gain: Color,
    val gainBg: Color,
    val loss: Color,
    val lossBg: Color,
    val warning: Color,
    val warningBg: Color,
    val cardBorder: Color,
    val textMuted: Color,
    val cyan: Color,
    val isDark: Boolean
)

val LocalStaterisColors = staticCompositionLocalOf {
    StaterisExtendedColors(
        gain = GainGreen,
        gainBg = GainGreenSoft,
        loss = LossRed,
        lossBg = LossRedSoft,
        warning = WarnAmber,
        warningBg = WarnAmberSoft,
        cardBorder = ObsidianBorder,
        textMuted = ObsidianTextMuted,
        cyan = CyanAccent,
        isDark = true
    )
}

private val ObsidianColorScheme = darkColorScheme(
    primary = Cobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF26313D),
    onPrimaryContainer = Color(0xFFC9D6E3),
    secondary = CyanAccent,
    onSecondary = Color(0xFF111A1D),
    secondaryContainer = Color(0xFF243034),
    onSecondaryContainer = Color(0xFFCADCE2),
    tertiary = IndigoAccent,
    background = ObsidianBg,
    onBackground = ObsidianTextPrimary,
    surface = ObsidianSurface,
    onSurface = ObsidianTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF262629),
    error = LossRed,
    onError = Color.White
)

private val OledColorScheme = ObsidianColorScheme.copy(
    background = OledBg,
    surface = OledSurface,
    surfaceVariant = OledSurfaceHigh,
    surfaceContainerLowest = OledBg,
    surfaceContainerLow = OledSurface,
    surfaceContainer = OledSurface,
    surfaceContainerHigh = OledSurfaceHigh,
    outline = OledBorder
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF3F6A96),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE5EE),
    onPrimaryContainer = Color(0xFF203448),
    secondary = Color(0xFF4F7D8C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE8EB),
    onSecondaryContainer = Color(0xFF223A42),
    tertiary = Color(0xFF65698F),
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightBg,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightBorder,
    outlineVariant = Color(0xFFE6E6E3),
    error = LossRedLight,
    onError = Color.White
)

@Composable
fun StaterisTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    oledPureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = when {
        useDark && oledPureBlack -> OledColorScheme
        useDark -> ObsidianColorScheme
        else -> LightColorScheme
    }
    val extended = if (useDark) {
        StaterisExtendedColors(
            gain = GainGreen,
            gainBg = GainGreenSoft,
            loss = LossRed,
            lossBg = LossRedSoft,
            warning = WarnAmber,
            warningBg = WarnAmberSoft,
            cardBorder = if (oledPureBlack) OledBorder else ObsidianBorder,
            textMuted = ObsidianTextMuted,
            cyan = CyanAccent,
            isDark = true
        )
    } else {
        StaterisExtendedColors(
            gain = GainGreenLight,
            gainBg = Color(0x142E8253),
            loss = LossRedLight,
            lossBg = Color(0x14B8433D),
            warning = Color(0xFFA9792A),
            warningBg = Color(0x14A9792A),
            cardBorder = LightBorder,
            textMuted = LightTextMuted,
            cyan = Color(0xFF4F7D8C),
            isDark = false
        )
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
