package io.github.tehcmanmax.stateris.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tehcmanmax.stateris.ui.theme.Cobalt
import io.github.tehcmanmax.stateris.ui.theme.CyanAccent
import io.github.tehcmanmax.stateris.ui.theme.GainGreen
import io.github.tehcmanmax.stateris.ui.theme.IndigoAccent

/**
 * App mark: an allocation ring (a portfolio split across holdings) around a rising line.
 * Same geometry as the launcher icon (res/drawable/ic_launcher_foreground.xml), cropped to the mark.
 */
@Composable
fun StaterisLogo(
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier.size(size)) {
        // Launcher icon coordinates span 24..84 on a 108 grid; map that 60-unit box onto the canvas.
        val u = minOf(this.size.width, this.size.height) / 60f
        fun p(x: Float, y: Float) = Offset((x - 24f) * u, (y - 24f) * u)

        val r = 26f * u
        val ring = Stroke(width = 7.5f * u, cap = StrokeCap.Butt)
        val topLeft = p(54f - 26f, 54f - 26f)
        val arcSize = Size(r * 2f, r * 2f)
        // 50% / 30% / 20% slices, clockwise from 12 o'clock, 12° gaps
        listOf(
            Triple(-84f, 168f, Cobalt),
            Triple(96f, 96f, CyanAccent),
            Triple(204f, 60f, IndigoAccent)
        ).forEach { (start, sweep, color) ->
            drawArc(color, start, sweep, useCenter = false, topLeft = topLeft, size = arcSize, style = ring)
        }

        val line = Path().apply {
            p(39.62f, 64.38f).let { moveTo(it.x, it.y) }
            p(48.38f, 55f).let { lineTo(it.x, it.y) }
            p(55.25f, 60.62f).let { lineTo(it.x, it.y) }
            p(67.75f, 46.25f).let { lineTo(it.x, it.y) }
        }
        drawPath(line, lineColor, style = Stroke(width = 4.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(GainGreen, radius = 4.4f * u, center = p(67.75f, 46.25f))
    }
}
