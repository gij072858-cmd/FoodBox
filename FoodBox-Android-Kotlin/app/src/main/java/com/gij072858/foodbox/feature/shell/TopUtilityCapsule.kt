package com.gij072858.foodbox.feature.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.MotionLevel

@Composable
fun BoxScope.TopUtilityCapsule(
    shown: Boolean,
    destination: Any?,
    active: SecondaryKind?,
    onOpen: (SecondaryKind) -> Unit,
) {
    val motion = LocalMotionLevel.current
    var expanded by remember(destination) { mutableStateOf(false) }
    val open = shown && expanded
    BackHandler(open) { expanded = false }
    if (open) {
        Box(Modifier.matchParentSize().pointerInput(destination) {
            detectTapGestures { expanded = false }
        })
    }
    val expandedWidth = 36.dp * SecondaryKind.entries.size + 8.dp
    val width by animateDpAsState(
        targetValue = if (open) expandedWidth else 44.dp,
        animationSpec = if (motion == MotionLevel.Off) FoodBoxMotion.spatial(motion)
        else spring(dampingRatio = 1f, stiffness = 520f),
        label = "topCapsuleWidth",
    )
    val sink by animateFloatAsState(
        targetValue = if (shown) 0f else 1f,
        animationSpec = FoodBoxMotion.spatial(motion),
        label = "topCapsuleSink",
    )
    if (!shown && sink >= 0.999f) return

    FrostedGlassSurface(
        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 24.dp)
            .graphicsLayer {
                translationY = -sink * (size.height + 64.dp.toPx())
                alpha = (1f - sink).coerceIn(0f, 1f)
            }
            .size(width, 44.dp),
        shape = CircleShape,
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(Modifier.fillMaxSize().clip(CircleShape)) {
            AnimatedVisibility(
                visible = open,
                modifier = Modifier.align(Alignment.CenterEnd),
                enter = fadeIn(FoodBoxMotion.alphaSpec(motion)),
                exit = fadeOut(FoodBoxMotion.alphaSpec(motion)),
            ) {
                Row(
                    Modifier.wrapContentWidth(Alignment.End, unbounded = true)
                        .width(expandedWidth).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SecondaryKind.entries.forEach { kind ->
                        CapsuleIcon(kind.icon, kind.label, open, selected = kind == active) {
                            expanded = false
                            onOpen(kind)
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = !open,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                enter = fadeIn(FoodBoxMotion.alphaSpec(motion)),
                exit = fadeOut(FoodBoxMotion.alphaSpec(motion)),
            ) {
                CapsuleIcon(FoodBoxIcons.Grid, "打开工具栏", shown && !open) { expanded = true }
            }
        }
    }
}

@Composable
private fun CapsuleIcon(icon: Int, label: String, enabled: Boolean, selected: Boolean? = null, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Box(
        Modifier.size(36.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
                if (selected != null) this.selected = selected
            }
            .springClickable(shape = CircleShape, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodIcon(icon, size = 20.dp, tint = if (selected == false) colors.inkMuted else colors.ink)
    }
}
