package com.gij072858.foodbox.feature.pantry

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.TypeLevel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 左滑露出动作词；越过阈值给强触感，松手执行并弹簧复位 */
@Composable
fun SwipeRow(
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val feedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val threshold = with(density) { 72.dp.toPx() }
    val limit = with(density) { 112.dp.toPx() }
    val offset = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    val action by rememberUpdatedState(onAction)
    Box(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .padding(end = 4.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            FoodText(
                actionLabel,
                TypeLevel.Body,
                Modifier.graphicsLayer { alpha = (-offset.value / threshold).coerceIn(0f, 1f) },
                color = if (armed) colors.ink else colors.inkMuted,
            )
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(motion) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val fire = armed
                            armed = false
                            if (fire) action()
                            scope.launch { offset.animateTo(0f, FoodBoxMotion.spatial(motion)) }
                        },
                        onDragCancel = {
                            armed = false
                            scope.launch { offset.animateTo(0f, FoodBoxMotion.spatial(motion)) }
                        },
                    ) { change, delta ->
                        change.consume()
                        val next = (offset.value + delta).coerceIn(-limit, 0f)
                        scope.launch { offset.snapTo(next) }
                        val nowArmed = -next >= threshold
                        if (nowArmed != armed) {
                            armed = nowArmed
                            if (nowArmed) feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                },
        ) {
            content()
        }
    }
}
