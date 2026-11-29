package com.gij072858.foodbox.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.domain.MotionLevel
import com.kyant.backdrop.Backdrop
import kotlin.math.abs
import kotlin.math.roundToInt

data class GlassIconTab(val icon: Int, val label: String, val dot: Boolean = false)

private class CapsuleMetrics(val height: Dp, val pad: Dp, val cell: Dp, val icon: Dp)

/** 底栏常规尺寸；紧凑尺寸与右上角工具胶囊同高同格（44 / 36 / 20） */
private val Regular = CapsuleMetrics(height = 60.dp, pad = 6.dp, cell = 64.dp, icon = 22.dp)
private val Compact = CapsuleMetrics(height = 44.dp, pad = 4.dp, cell = 36.dp, icon = 20.dp)

/** 底栏与页内切换共用同一套玻璃、透镜位移和速度拉伸。页内传入环境光背景源并用紧凑尺寸。 */
@Composable
fun GlassIconCapsule(
    items: List<GlassIconTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalContentBackdrop.current,
    compact: Boolean = false,
) {
    if (items.isEmpty()) return
    val m = if (compact) Compact else Regular
    val CapsuleHeight = m.height
    val CapsulePad = m.pad
    val Cell = m.cell
    val motion = LocalMotionLevel.current
    val colors = LocalFoodBoxColors.current
    val index = selectedIndex.coerceIn(items.indices)
    val pill = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index, motion) {
        if (motion == MotionLevel.Off) {
            pill.snapTo(index.toFloat())
        } else {
            pill.animateTo(index.toFloat(), spring(dampingRatio = 0.72f, stiffness = 360f))
        }
    }
    val width by animateDpAsState(
        targetValue = CapsulePad * 2 + Cell * items.size,
        animationSpec = FoodBoxMotion.spatial(motion),
        label = "capsuleWidth",
    )
    val stepPx = with(LocalDensity.current) { Cell.toPx() }
    val stretchOn = motion == MotionLevel.Full

    LiquidGlassSurface(
        modifier = modifier.width(width).height(CapsuleHeight),
        shape = CircleShape,
        backdrop = backdrop,
    ) {
        Box(Modifier.fillMaxSize().padding(CapsulePad).clip(CircleShape)) {
            Box(
                Modifier
                    .offset { IntOffset((pill.value * stepPx).roundToInt(), 0) }
                    .graphicsLayer {
                        val stretch = if (stretchOn) (abs(pill.velocity) * 0.028f).coerceIn(0f, 0.14f) else 0f
                        scaleX = 1f + stretch
                        scaleY = 1f - stretch * 0.18f
                    }
                    .width(Cell)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(pillFill())
                    .border(0.5.dp, pillEdge(), CircleShape),
            )
            Row(Modifier.fillMaxSize().selectableGroup()) {
                items.forEachIndexed { itemIndex, item ->
                    Box(
                        Modifier
                            .width(Cell)
                            .fillMaxHeight()
                            .semantics {
                                contentDescription = item.label
                                selected = itemIndex == index
                                role = Role.Tab
                            }
                            .springClickable(shape = CircleShape) { onSelect(itemIndex) },
                        contentAlignment = Alignment.Center,
                    ) {
                        NavIcon(icon = item.icon, selected = itemIndex == index, size = m.icon)
                        if (item.dot) {
                            Box(
                                Modifier.offset(x = m.icon / 2, y = -(m.icon / 2) + 1.dp).size(5.dp)
                                    .clip(CircleShape).background(colors.ink),
                            )
                        }
                    }
                }
            }
        }
    }
}
