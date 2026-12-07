package io.github.tehcmanmax.stateris.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun StaterisLogo(
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.44f
        val d = r * 0.707f

        val oct = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + d, cy - d)
            lineTo(cx + r, cy)
            lineTo(cx + d, cy + d)
            lineTo(cx, cy + r)
            lineTo(cx - d, cy + d)
            lineTo(cx - r, cy)
            lineTo(cx - d, cy - d)
            close()
        }
        drawPath(oct, color = Color(0x1F22D3EE))
        drawPath(
            path = oct,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF22D3EE), Color(0xFF3B82F6), Color(0xFF6366F1)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            style = Stroke(width = w * 0.065f, join = StrokeJoin.Round)
        )

        val upper = Path().apply {
            moveTo(cx, cy - r * 0.72f)
            lineTo(cx + r * 0.52f, cy - r * 0.14f)
            lineTo(cx, cy + r * 0.05f)
            lineTo(cx - r * 0.52f, cy - r * 0.14f)
            close()
        }
        drawPath(
            path = upper,
            brush = Brush.linearGradient(listOf(Color(0xFF67E8F9), Color(0xFF3B82F6)))
        )

        val lower = Path().apply {
            moveTo(cx, cy + r * 0.72f)
            lineTo(cx - r * 0.52f, cy + r * 0.14f)
            lineTo(cx, cy - r * 0.05f)
            lineTo(cx + r * 0.52f, cy + r * 0.14f)
            close()
        }
        drawPath(
            path = lower,
            brush = Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF4F46E5)))
        )

        drawLine(
            color = Color(0xFFE0F2FE),
            start = Offset(cx - r * 0.62f, cy),
            end = Offset(cx + r * 0.62f, cy),
            strokeWidth = w * 0.045f,
            cap = StrokeCap.Round
        )

        val spark = Path().apply {
            val sr = r * 0.14f
            moveTo(cx, cy - sr)
            lineTo(cx + sr, cy)
            lineTo(cx, cy + sr)
            lineTo(cx - sr, cy)
            close()
        }
        drawPath(spark, color = Color(0xFFF8FAFC))
    }
}
