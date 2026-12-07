package io.github.tehcmanmax.stateris.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens

/**
 * Switch with explicit colours: the Material defaults draw the "off" state with outline-on-surface
 * tones that nearly disappear on dark cards.
 */
@Composable
fun StaterisSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val cs = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = cs.onPrimary,
            checkedTrackColor = cs.primary,
            checkedBorderColor = cs.primary,
            checkedIconColor = cs.primary,
            uncheckedThumbColor = cs.onSurfaceVariant,
            uncheckedTrackColor = cs.surfaceContainerHighest,
            uncheckedBorderColor = cs.outline,
            uncheckedIconColor = cs.surfaceContainerHighest
        )
    )
}

/** Filter chip colours with a clearly filled selected state. [accent] tints the selection (e.g. buy/sell). */
@Composable
fun staterisChipColors(accent: Color? = null): SelectableChipColors {
    val ext = StaterisThemeTokens.ext
    val cs = MaterialTheme.colorScheme
    val selectedBg = accent?.copy(alpha = if (ext.isDark) 0.26f else 0.16f) ?: ext.selectedBg
    val selectedFg = accent ?: ext.onSelected
    return FilterChipDefaults.filterChipColors(
        containerColor = cs.surface,
        labelColor = cs.onSurfaceVariant,
        iconColor = cs.onSurfaceVariant,
        selectedContainerColor = selectedBg,
        selectedLabelColor = selectedFg,
        selectedLeadingIconColor = selectedFg,
        selectedTrailingIconColor = selectedFg
    )
}

@Composable
fun staterisChipBorder(selected: Boolean, accent: Color? = null): BorderStroke {
    val cs = MaterialTheme.colorScheme
    return FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = selected,
        borderColor = cs.outlineVariant,
        selectedBorderColor = (accent ?: cs.primary).copy(alpha = 0.55f),
        borderWidth = 1.dp,
        selectedBorderWidth = 1.dp
    )
}

/**
 * Compact segmented selector (time ranges, theme mode). The selected segment is filled so it
 * stands out on any background.
 */
@Composable
fun <T> SegmentedSelector(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val ext = StaterisThemeTokens.ext
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surfaceContainerHigh)
            .border(1.dp, ext.cardBorder, shape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { option ->
            val isSel = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(if (compact) 30.dp else 36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSel) cs.primary else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(option) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label(option),
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                    color = if (isSel) cs.onPrimary else cs.onSurfaceVariant,
                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}
