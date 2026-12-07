package io.github.tehcmanmax.stateris.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.tehcmanmax.stateris.domain.model.AccentPalette
import io.github.tehcmanmax.stateris.domain.model.AppThemeMode
import io.github.tehcmanmax.stateris.domain.model.DarkStyle
import io.github.tehcmanmax.stateris.ui.components.SegmentedSelector
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import io.github.tehcmanmax.stateris.ui.theme.scheme
import io.github.tehcmanmax.stateris.ui.theme.surfaces

/** Theme mode, accent colour and dark background pickers. */
@Composable
internal fun AppearanceSettings(
    themeMode: AppThemeMode,
    accent: AccentPalette,
    darkStyle: DarkStyle,
    onThemeMode: (AppThemeMode) -> Unit,
    onAccent: (AccentPalette) -> Unit,
    onDarkStyle: (DarkStyle) -> Unit
) {
    val ext = StaterisThemeTokens.ext
    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Mode")
            SegmentedSelector(
                options = AppThemeMode.entries,
                selected = themeMode,
                label = { it.label },
                onSelect = onThemeMode
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FieldLabel("Accent colour", Modifier.weight(1f))
                Text(accent.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AccentPalette.entries.forEach { p ->
                    AccentSwatch(
                        color = p.scheme().let { if (ext.isDark) it.dark.primary else it.light.primary },
                        label = p.label,
                        selected = p == accent,
                        onClick = { onAccent(p) }
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldLabel("Dark background")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DarkStyle.entries.forEach { style ->
                    DarkStyleCard(
                        style = style,
                        accent = accent.scheme().dark.primary,
                        selected = style == darkStyle,
                        onClick = { onDarkStyle(style) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (themeMode == AppThemeMode.LIGHT) {
                Text(
                    "Used when the app is in dark mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun AccentSwatch(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .border(2.dp, if (selected) cs.onSurface else Color.Transparent, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = "$label accent"
                this.selected = selected
            },
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = if (color.luminance() > 0.45f) Color(0xFF111214) else Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

@Composable
private fun DarkStyleCard(
    style: DarkStyle,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val s = style.surfaces()
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) cs.primary else StaterisThemeTokens.ext.cardBorder, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
    ) {
        // Mini preview: background, a card, a text line and an accent bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(s.background)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(s.surface)
                    .border(1.dp, s.border, RoundedCornerShape(4.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.width(34.dp).height(4.dp).clip(CircleShape).background(s.textPrimary))
                Box(Modifier.width(22.dp).height(4.dp).clip(CircleShape).background(s.textMuted))
            }
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(accent))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (selected) StaterisThemeTokens.ext.selectedBg else cs.surfaceContainerHigh)
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = StaterisThemeTokens.ext.onSelected, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                style.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) StaterisThemeTokens.ext.onSelected else cs.onSurfaceVariant
            )
        }
    }
}
