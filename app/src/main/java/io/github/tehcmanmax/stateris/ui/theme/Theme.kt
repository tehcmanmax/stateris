package io.github.tehcmanmax.stateris.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.tehcmanmax.stateris.domain.model.AppThemeMode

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
    primaryContainer = Color(0xFF172B4D),
    onPrimaryContainer = Color(0xFFBFDBFE),
    secondary = CyanAccent,
    onSecondary = Color(0xFF042029),
    secondaryContainer = Color(0xFF0F2936),
    onSecondaryContainer = Color(0xFFA5F3FC),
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
    outlineVariant = Color(0xFF1A2233),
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
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF164E63),
    tertiary = Color(0xFF4F46E5),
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
    outlineVariant = Color(0xFFE2E8F0),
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
            gainBg = Color(0x1A059669),
            loss = LossRedLight,
            lossBg = Color(0x1AE11D48),
            warning = Color(0xFFD97706),
            warningBg = Color(0x1AD97706),
            cardBorder = LightBorder,
            textMuted = LightTextMuted,
            cyan = Color(0xFF0891B2),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalStaterisColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = StaterisTypography,
            content = content
        )
    }
}

object StaterisThemeTokens {
    val ext: StaterisExtendedColors
        @Composable get() = LocalStaterisColors.current
}
