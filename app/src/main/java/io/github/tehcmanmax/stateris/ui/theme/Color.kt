package io.github.tehcmanmax.stateris.ui.theme

import androidx.compose.ui.graphics.Color
import io.github.tehcmanmax.stateris.domain.model.AccentPalette
import io.github.tehcmanmax.stateris.domain.model.DarkStyle

// Brand mark colours (logo / launcher icon). Fixed, independent of the chosen accent.
val Cobalt = Color(0xFF5B83B0)
val CyanAccent = Color(0xFF7FA7B5)
val IndigoAccent = Color(0xFF8A8FB5)
val GainGreen = Color(0xFF4FAF7A)

// Semantic colours
val GainDark = Color(0xFF5CC48A)
val GainLight = Color(0xFF1E7A48)
val LossDark = Color(0xFFF07B74)
val LossLight = Color(0xFFB3382F)
val WarnDark = Color(0xFFE5B457)
val WarnLight = Color(0xFF8F6410)
val IncomeDark = Color(0xFFAE9CF0)
val IncomeLight = Color(0xFF5B47B8)

/** Neutral surfaces and text for one background family. */
data class SurfacePalette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    /** Card and divider borders. */
    val border: Color,
    /** Control outlines (switch thumbs, text fields, chip borders): must stay clearly visible. */
    val outline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

// Dark backgrounds are separated by clear steps (bg → card → raised → control), so cards,
// chips and toggles read without squinting. Muted text keeps ≥ 4.5:1 on cards.
val GraphiteSurfaces = SurfacePalette(
    background = Color(0xFF111214),
    surface = Color(0xFF1C1D21),
    surfaceHigh = Color(0xFF26282D),
    surfaceHighest = Color(0xFF313338),
    border = Color(0xFF34363C),
    outline = Color(0xFF8C8F97),
    textPrimary = Color(0xFFEDEEF0),
    textSecondary = Color(0xFFBDBFC5),
    textMuted = Color(0xFF979AA1)
)

val MidnightSurfaces = SurfacePalette(
    background = Color(0xFF0B1020),
    surface = Color(0xFF141B2D),
    surfaceHigh = Color(0xFF1D2539),
    surfaceHighest = Color(0xFF283147),
    border = Color(0xFF2E3850),
    outline = Color(0xFF8B95AE),
    textPrimary = Color(0xFFE9EDF6),
    textSecondary = Color(0xFFB6BED1),
    textMuted = Color(0xFF8F98AE)
)

val OledSurfaces = SurfacePalette(
    background = Color(0xFF000000),
    surface = Color(0xFF111113),
    surfaceHigh = Color(0xFF1B1C1F),
    surfaceHighest = Color(0xFF26272B),
    border = Color(0xFF2D2E33),
    outline = Color(0xFF888B92),
    textPrimary = Color(0xFFEDEEF0),
    textSecondary = Color(0xFFBDBFC5),
    textMuted = Color(0xFF95989F)
)

val LightSurfaces = SurfacePalette(
    background = Color(0xFFF2F3F5),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFEAEBEE),
    surfaceHighest = Color(0xFFDFE1E5),
    border = Color(0xFFD5D8DD),
    outline = Color(0xFF737780),
    textPrimary = Color(0xFF17181B),
    textSecondary = Color(0xFF474A52),
    textMuted = Color(0xFF666A73)
)

fun DarkStyle.surfaces(): SurfacePalette = when (this) {
    DarkStyle.GRAPHITE -> GraphiteSurfaces
    DarkStyle.MIDNIGHT -> MidnightSurfaces
    DarkStyle.OLED -> OledSurfaces
}

/** Accent tones for one palette, tuned separately for dark and light backgrounds. */
data class AccentTones(
    val primary: Color,
    val onPrimary: Color,
    val container: Color,
    val onContainer: Color
)

data class AccentScheme(val dark: AccentTones, val light: AccentTones) {
    /** Swatch shown in the picker. */
    val swatch: Color get() = dark.primary
}

fun AccentPalette.scheme(): AccentScheme = when (this) {
    AccentPalette.COBALT -> AccentScheme(
        dark = AccentTones(Color(0xFF82A9DB), Color(0xFF0B1A2E), Color(0xFF223956), Color(0xFFD5E4F8)),
        light = AccentTones(Color(0xFF2F5E95), Color.White, Color(0xFFDCE7F5), Color(0xFF102A48))
    )
    AccentPalette.EMERALD -> AccentScheme(
        dark = AccentTones(Color(0xFF63CC9A), Color(0xFF032112), Color(0xFF173F2C), Color(0xFFC9F2DC)),
        light = AccentTones(Color(0xFF1C774E), Color.White, Color(0xFFD3F0E1), Color(0xFF08321F))
    )
    AccentPalette.GOLD -> AccentScheme(
        dark = AccentTones(Color(0xFFE3BA5F), Color(0xFF2A1D00), Color(0xFF4A3912), Color(0xFFFBE7BC)),
        light = AccentTones(Color(0xFF85600F), Color.White, Color(0xFFF6E7C4), Color(0xFF3A2800))
    )
    AccentPalette.VIOLET -> AccentScheme(
        dark = AccentTones(Color(0xFFB2A1F2), Color(0xFF1C1240), Color(0xFF352A62), Color(0xFFE7E0FF)),
        light = AccentTones(Color(0xFF5A46B6), Color.White, Color(0xFFE6E0FB), Color(0xFF221556))
    )
    AccentPalette.ROSE -> AccentScheme(
        dark = AccentTones(Color(0xFFF093AB), Color(0xFF3A0716), Color(0xFF5A2333), Color(0xFFFFD9E2)),
        light = AccentTones(Color(0xFFA6345A), Color.White, Color(0xFFF9DDE5), Color(0xFF3F0A1C))
    )
    AccentPalette.TEAL -> AccentScheme(
        dark = AccentTones(Color(0xFF5FCACA), Color(0xFF002222), Color(0xFF134444), Color(0xFFC4F1F0)),
        light = AccentTones(Color(0xFF126E6D), Color.White, Color(0xFFCDEDEC), Color(0xFF002F2F))
    )
    AccentPalette.GRAPHITE -> AccentScheme(
        dark = AccentTones(Color(0xFFCDD0D7), Color(0xFF17181B), Color(0xFF383A40), Color(0xFFEDEEF0)),
        light = AccentTones(Color(0xFF3B3E46), Color.White, Color(0xFFE1E3E7), Color(0xFF17181B))
    )
}
