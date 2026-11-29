package com.gij072858.foodbox.feature.schedule

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalFoodBoxType
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.forDisplay
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.Timeline
import com.gij072858.foodbox.core.domain.TimelineStep
import kotlin.math.abs
import kotlin.math.max

private data class BlockGeometry(val x: Float, val y: Float, val width: Float)

@Composable
fun TimelineCanvas(timeline: Timeline) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val density = LocalDensity.current
    val microSize = LocalFoodBoxType.current.micro.fontSize
    val scroll = rememberScrollState()
    var selected by remember { mutableStateOf<TimelineStep?>(null) }
    var previous by remember { mutableStateOf(timeline) }
    var target by remember { mutableStateOf(timeline) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(timeline, motion) {
        previous = target
        target = timeline
        if (motion == MotionLevel.Off) progress.snapTo(1f)
        else {
            progress.snapTo(0f)
            progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 280f))
        }
    }
    if (timeline.lanes.isEmpty()) {
        FoodText("暂无步骤", TypeLevel.Meta, color = colors.inkFaint)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val left = with(density) { 78.dp.toPx() }
        val row = with(density) { 62.dp.toPx() }
        val header = with(density) { 36.dp.toPx() }
        val minMinute = with(density) { minOf(14.dp.toPx(), 2800.dp.toPx() / timeline.totalMinutes.coerceAtLeast(1)) }
        val minute = max(minMinute, (with(density) { maxWidth.toPx() } - left - 16f) /
            timeline.totalMinutes.coerceAtLeast(1))
        val widthPx = max(with(density) { maxWidth.toPx() }, left + (timeline.totalMinutes + 2) * minute)
        val canvasWidth = with(density) { widthPx.toDp() }
        val height = with(density) { (header + timeline.lanes.size * row + 12f).toDp() }
        val old = remember(previous, minute) { geometry(previous, left, row, header, minute) }
        val current = remember(target, minute) { geometry(target, left, row, header, minute) }
        val paint = remember(colors.ink, density, microSize) {
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.ink.toArgb()
                textSize = with(density) { microSize.toPx() }
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            }
        }
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
            Canvas(Modifier.width(canvasWidth).height(height).pointerInput(timeline, minute) {
                detectTapGestures { tap ->
                    val minHit = with(density) { 48.dp.toPx() }
                    selected = timeline.lanes.flatMapIndexed { lane, data ->
                        data.steps.mapNotNull { step ->
                            val x = left + step.start * minute
                            val width = max(step.minutes * minute, minHit)
                            val y = header + lane * row
                            if (tap.x in (x - (width - step.minutes * minute) / 2f)..(x + width) &&
                                tap.y in (y - 8f)..(y + row - 4f)) step else null
                        }
                    }.minByOrNull { abs((left + (it.start + it.end) * minute / 2f) - tap.x) }
                }
            }) {
                val subtle = colors.hairline
                val tickSize = maxOf(5, ((timeline.totalMinutes.toLong() + 299) / 300 * 5).toInt())
                for (tick in 0..timeline.totalMinutes step tickSize) {
                    val x = left + tick * minute
                    drawLine(subtle, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                    drawContext.canvas.nativeCanvas.drawText("${tick}分", x + 3f, header * 0.55f, paint)
                }
                timeline.lanes.forEachIndexed { index, lane ->
                    val y = header + index * row
                    drawLine(subtle, Offset(0f, y + row - 4f), Offset(size.width, y + row - 4f), 1f)
                    drawContext.canvas.nativeCanvas.drawText(lane.label, 4f, y + row / 2f, paint)
                    lane.steps.forEach { step ->
                        val key = step.recipeId to step.stepIndex
                        val end = current[key] ?: BlockGeometry(left + step.start * minute, y + 5f,
                            max(8f, step.minutes * minute))
                        val start = old[key] ?: end
                        val p = progress.value
                        val x = start.x + (end.x - start.x) * p
                        val top = start.y + (end.y - start.y) * p
                        val w = start.width + (end.width - start.width) * p
                        val fill = when (lane.resource) {
                            "stove" -> colors.palettes[3][0]
                            "board" -> colors.palettes[0][1]
                            "waiting" -> colors.palettes[2][0]
                            else -> colors.palettes[1][0]
                        }.copy(alpha = if (colors.isDark) 0.72f else 0.82f)
                        drawRoundRect(fill, Offset(x, top), Size(w, row - 16f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f))
                        drawRoundRect(colors.ink.copy(alpha = 0.24f), Offset(x, top), Size(w, row - 16f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10f), style = Stroke(1f))
                        if (step.waiting) {
                            var stripe = x + 8f
                            while (stripe < x + w - 5f) {
                                drawLine(colors.ink.copy(alpha = 0.2f), Offset(stripe, top + row - 18f),
                                    Offset((stripe + 12f).coerceAtMost(x + w - 4f), top + 4f), 1f)
                                stripe += 14f
                            }
                        }
                        if (w >= 26f) drawContext.canvas.nativeCanvas.drawText(
                            "${step.recipeName.forDisplay().firstOrNull() ?: '菜'}·${step.stepIndex}", x + 6f,
                            top + (row - 16f) / 2f + 4f, paint)
                    }
                }
            }
            }
            selected?.let { step ->
                FrostedGlassSurface(Modifier.align(Alignment.TopCenter).padding(top = 4.dp).height(40.dp),
                    shape = CircleShape, backdrop = LocalAmbientBackdrop.current) {
                    FoodText("${step.recipeName} · 第${step.stepIndex}步 · ${step.minutes}分", TypeLevel.Meta,
                        Modifier.padding(horizontal = 14.dp, vertical = 11.dp))
                }
            }
        }
    }
}

private fun geometry(timeline: Timeline, left: Float, row: Float, header: Float, minute: Float): Map<Pair<Long, Int>, BlockGeometry> =
    buildMap {
        timeline.lanes.forEachIndexed { index, lane ->
            lane.steps.forEach { step -> put(step.recipeId to step.stepIndex,
                BlockGeometry(left + step.start * minute, header + index * row + 5f,
                    max(8f, step.minutes * minute))) }
        }
    }
