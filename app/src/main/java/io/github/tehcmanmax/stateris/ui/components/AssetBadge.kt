package io.github.tehcmanmax.stateris.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

@Composable
fun AssetBadge(
    symbol: String,
    imageUrl: String?,
    accentColorHex: Long,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val accent = Color(if (accentColorHex == 0L) 0xFF3B82F6L else accentColorHex)
    var imageLoaded by remember(imageUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.12f))
                )
            )
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!imageLoaded) {
            val monogram = symbol.uppercase().take(if (symbol.length <= 3) symbol.length else 3)
            val fontSize = when {
                size <= 28.dp -> 9.sp
                monogram.length >= 3 -> (size.value * 0.27f).sp
                else -> (size.value * 0.34f).sp
            }
            Text(
                text = monogram,
                color = accent.copy(alpha = 0.95f),
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                maxLines = 1
            )
        }
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = symbol,
                contentScale = ContentScale.Crop,
                onSuccess = { imageLoaded = true },
                onError = { imageLoaded = false },
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }
    }
}
