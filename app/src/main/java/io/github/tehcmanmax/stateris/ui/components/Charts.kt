package io.github.tehcmanmax.stateris.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tehcmanmax.stateris.domain.model.AllocationSlice
import io.github.tehcmanmax.stateris.domain.model.ChartPoint
import io.github.tehcmanmax.stateris.ui.theme.StaterisThemeTokens
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Interactive scrubbable area/line chart with smooth cubic interpolation,
 * baseline dashed marker, glowing hover cursor, and haptic tick feedback.
 */
@Composable
fun InteractiveLineChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    height: Dp = 190.dp,
    lineColor: Color? = null,
    showBaseline: Boolean = true,
    onPointSelected: (ChartPoint?) -> Unit = {}
) {
    val ext = StaterisThemeTokens.ext
    val haptics = LocalHapticFeedback.current
    val validPoints = remember(points) { points.filter { it.value.isFinite() } }
    var activeIndex by remember(validPoints) { mutableIntStateOf(-1) }

    LaunchedEffect(points) {
        onPointSelected(null)
    }

    if (validPoints.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Not enough price history yet",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted
            )
        }
        return
    }

    val isUp = validPoints.last().value >= validPoints.first().value
    val strokeColor = lineColor ?: if (isUp) ext.gain else ext.loss
    val baselineColor = ext.textMuted.copy(alpha = 0.28f)
    val guideColor = strokeColor.copy(alpha = 0.45f)

    fun updateSelection(x: Float, width: Float) {
        if (width <= 0f) return
        val frac = (x / width).coerceIn(0f, 1f)
        val idx = (frac * (validPoints.size - 1)).roundToInt().coerceIn(0, validPoints.lastIndex)
        if (idx != activeIndex) {
            activeIndex = idx
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onPointSelected(validPoints[idx])
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(validPoints) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> updateSelection(offset.x, size.width.toFloat()) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateSelection(change.position.x, size.width.toFloat())
                    },
                    onDragEnd = {
                        activeIndex = -1
                        onPointSelected(null)
                    },
                    onDragCancel = {
                        activeIndex = -1
                        onPointSelected(null)
                    }
                )
            }
            .pointerInput(validPoints) {
                detectTapGestures(
                    onPress = { offset ->
                        updateSelection(offset.x, size.width.toFloat())
                        tryAwaitRelease()
                        activeIndex = -1
                        onPointSelected(null)
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val padTop = 14.dp.toPx()
        val padBottom = 10.dp.toPx()
        val usableH = (h - padTop - padBottom).coerceAtLeast(1f)

        val minVal = validPoints.minOf { it.value }
        val maxVal = validPoints.maxOf { it.value }
        val span = (maxVal - minVal).let { if (it < 1e-12) (maxVal * 0.02).coerceAtLeast(1.0) else it }

        fun yFor(v: Double): Float {
            val norm = ((v - minVal) / span).toFloat().coerceIn(0f, 1f)
            return padTop + usableH * (1f - norm)
        }

        val coords = validPoints.mapIndexed { idx, pt ->
            val x = (idx.toFloat() / (validPoints.size - 1).toFloat()) * w
            Offset(x, yFor(pt.value))
        }

        if (showBaseline) {
            val baseY = yFor(validPoints.first().value)
            drawLine(
                color = baselineColor,
                start = Offset(0f, baseY),
                end = Offset(w, baseY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            )
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 1 until coords.size) {
                val p0 = coords[i - 1]
                val p1 = coords[i]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, h)
            lineTo(coords.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.08f), strokeColor.copy(alpha = 0.08f)),
                startY = padTop,
                endY = h
            )
        )

        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        if (activeIndex in coords.indices) {
            val sel = coords[activeIndex]
            drawLine(
                color = guideColor,
                start = Offset(sel.x, 0f),
                end = Offset(sel.x, h),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
            )
            drawCircle(color = strokeColor.copy(alpha = 0.25f), radius = 12.dp.toPx(), center = sel)
            drawCircle(color = strokeColor, radius = 5.5.dp.toPx(), center = sel)
            drawCircle(color = Color.White, radius = 2.5.dp.toPx(), center = sel)
        } else {
            val last = coords.last()
            drawCircle(color = strokeColor.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = last)
            drawCircle(color = strokeColor, radius = 3.2.dp.toPx(), center = last)
        }
    }
}

/** Compact inline 7d sparkline for holding & market list rows. */
@Composable
fun SparklineChart(
    values: List<Double>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = StaterisThemeTokens.ext
    val color = if (isPositive) ext.gain else ext.loss
    val validValues = remember(values) { values.filter { it.isFinite() } }
    Canvas(modifier = modifier) {
        if (validValues.size < 2) {
            drawLine(
                color = ext.textMuted.copy(alpha = 0.3f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }
        val min = validValues.min()
        val max = validValues.max()
        val span = (max - min).let { if (it < 1e-12) 1.0 else it }
        val pad = 2.dp.toPx()
        val usableH = (size.height - pad * 2).coerceAtLeast(1f)
        val path = Path()
        validValues.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (validValues.size - 1).toFloat()) * size.width
            val y = pad + usableH * (1f - ((v - min) / span).toFloat())
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/** Interactive segmented donut allocation chart with center slot & tap-to-highlight. */
@Composable
fun DonutAllocationChart(
    slices: List<AllocationSlice>,
    selectedId: String?,
    onSelect: (AllocationSlice?) -> Unit,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 26.dp,
    centerContent: @Composable () -> Unit
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val validSlices = remember(slices) { slices.filter { it.valueUsd.isFinite() && it.valueUsd > 0.0 } }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(validSlices, selectedId) {
                    detectTapGestures { offset ->
                        if (validSlices.isEmpty()) return@detectTapGestures
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx, dy)
                        val radius = minOf(cx, cy)
                        if (dist < radius * 0.42f || dist > radius) {
                            onSelect(null)
                            return@detectTapGestures
                        }
                        var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        if (deg < 0f) deg += 360f
                        val total = validSlices.sumOf { it.valueUsd }.coerceAtLeast(1e-9)
                        var acc = 0f
                        for (s in validSlices) {
                            val sweep = ((s.valueUsd / total) * 360.0).toFloat()
                            if (deg >= acc && deg <= acc + sweep) {
                                onSelect(if (selectedId == s.id) null else s)
                                return@detectTapGestures
                            }
                            acc += sweep
                        }
                    }
                }
        ) {
            val baseStroke = strokeWidth.toPx()
            val inset = baseStroke * 0.72f
            val arcSize = Size(
                (size.width - inset * 2).coerceAtLeast(0f),
                (size.height - inset * 2).coerceAtLeast(0f)
            )
            val topLeft = Offset(inset, inset)

            val total = validSlices.sumOf { it.valueUsd }
            if (validSlices.isEmpty() || !total.isFinite() || total <= 0.0) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = baseStroke)
                )
                return@Canvas
            }

            val gapDeg = if (validSlices.size > 1) 2.2f else 0f
            var startAngle = -90f
            for (slice in validSlices) {
                val rawSweep = ((slice.valueUsd / total) * 360.0).toFloat()
                val sweep = (rawSweep - gapDeg).coerceAtLeast(1.2f)
                val isSelected = selectedId == slice.id
                val dimmed = selectedId != null && !isSelected
                val color = Color(slice.colorHex).copy(alpha = if (dimmed) 0.35f else 1f)
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(
                        width = if (isSelected) baseStroke * 1.24f else baseStroke,
                        cap = StrokeCap.Butt
                    )
                )
                startAngle += rawSweep
            }
        }
        centerContent()
    }
}
