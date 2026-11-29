package com.gij072858.foodbox.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.domain.MotionLevel
import kotlinx.coroutines.launch

/**
 * 收藏星标：已收藏为暖黄，未收藏为淡墨。
 * 刚收藏时弹一下（放大 1.35 + 轻转 -14°，弹簧回位）；取消只做颜色回落，不弹。
 * 首次进入页面不播放，避免已收藏的菜一打开就跳。
 */
@Composable
fun FavoriteStar(
    favorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val tint by animateColorAsState(
        if (favorite) colors.star else colors.inkFaint,
        spring(dampingRatio = 1f, stiffness = 500f),
        label = "starTint",
    )
    val scale = remember { Animatable(1f) }
    val turn = remember { Animatable(0f) }
    val initial = remember { booleanArrayOf(true) }
    LaunchedEffect(favorite) {
        if (initial[0]) { initial[0] = false; return@LaunchedEffect }
        if (!favorite || motion == MotionLevel.Off) return@LaunchedEffect
        launch {
            scale.animateTo(1.35f, tween(110))
            scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
        }
        launch {
            turn.animateTo(-14f, tween(110))
            turn.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 380f))
        }
    }
    Box(
        modifier
            .size(44.dp)
            .semantics {
                role = Role.Button
                contentDescription = if (favorite) "取消收藏" else "收藏"
                stateDescription = if (favorite) "已收藏" else "未收藏"
            }
            .springClickable(shape = CircleShape, haptic = if (favorite) Haptic.Light else Haptic.Strong, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        FoodIcon(
            FoodBoxIcons.Star,
            Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = turn.value
            },
            size = size,
            tint = tint,
        )
    }
}
