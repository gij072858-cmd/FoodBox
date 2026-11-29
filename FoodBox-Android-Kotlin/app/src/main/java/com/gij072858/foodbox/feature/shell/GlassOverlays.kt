package com.gij072858.foodbox.feature.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.domain.MotionLevel
import kotlinx.coroutines.delay

// 这些弹层都放在内容录制层之外，采样 LocalContentBackdrop，模糊身后真实的页面

@Composable
private fun overlayProgress(visible: Boolean, label: String): Float {
    val motion = LocalMotionLevel.current
    val p by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (motion == MotionLevel.Off) snap() else spring(dampingRatio = 0.86f, stiffness = 420f),
        label = label,
    )
    return p
}

@Composable
private fun Scrim(progress: () -> Float, onDismiss: () -> Unit) {
    val scrim = LocalFoodBoxColors.current.scrim
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = progress() }
            .background(scrim)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
    )
}

/** 底部弹出的毛玻璃面板 */
@Composable
fun GlassSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = overlayProgress(visible, "sheet")
    if (!visible && progress <= 0.001f) return
    BackHandler(enabled = visible, onBack = onDismiss)
    val colors = LocalFoodBoxColors.current
    Box(Modifier.fillMaxSize()) {
        Scrim({ progress }, onDismiss)
        FrostedGlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = (1f - progress) * size.height },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            tint = colors.panelTint,
            dim = { progress },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(top = 10.dp, bottom = 20.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.inkFaint),
                )
                Spacer(Modifier.height(16.dp))
                content()
            }
        }
    }
}

/** 居中的毛玻璃弹窗 */
@Composable
fun GlassDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = overlayProgress(visible, "dialog")
    if (!visible && progress <= 0.001f) return
    BackHandler(enabled = visible, onBack = onDismiss)
    val colors = LocalFoodBoxColors.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Scrim({ progress }, onDismiss)
        FrostedGlassSurface(
            modifier = Modifier
                .width(300.dp)
                .graphicsLayer {
                    val s = 0.92f + 0.08f * progress
                    scaleX = s
                    scaleY = s
                    alpha = progress
                },
            shape = RoundedCornerShape(24.dp),
            tint = colors.panelTint,
            dim = { progress },
        ) {
            Column(Modifier.fillMaxWidth().padding(24.dp), content = content)
        }
    }
}

@Stable
class ToastState {
    var message by mutableStateOf<String?>(null)
        internal set
    internal var serial by mutableIntStateOf(0)

    /** 单行短语；新的一条会顶掉旧的 */
    fun show(text: String) {
        message = text
        serial++
    }
}

/** 壳提供的全局轻提示；各页面经它发提示，不各自持有 */
val LocalToast = staticCompositionLocalOf { ToastState() }

/** 顶部毛玻璃细胶囊轻提示，约 2 秒后弹簧退出 */
@Composable
fun GlassToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val motion = LocalMotionLevel.current
    LaunchedEffect(state.serial) {
        if (state.message != null) {
            delay(2000)
            state.message = null
        }
    }
    // 退场动画期间仍显示最后一条
    val last = remember { arrayOf("") }
    state.message?.let { last[0] = it }
    AnimatedVisibility(
        visible = state.message != null,
        modifier = modifier.statusBarsPadding().padding(top = 8.dp),
        enter = slideInVertically(FoodBoxMotion.offsetSpec(motion)) { -it * 2 } + fadeIn(FoodBoxMotion.alphaSpec(motion)),
        exit = slideOutVertically(FoodBoxMotion.offsetSpec(motion)) { -it * 2 } + fadeOut(FoodBoxMotion.alphaSpec(motion)),
    ) {
        FrostedGlassSurface(
            modifier = Modifier.height(36.dp),
            shape = CircleShape,
            contentAlignment = Alignment.Center,
        ) {
            FoodText(last[0], TypeLevel.Body, modifier = Modifier.padding(horizontal = 18.dp), maxLines = 1)
        }
    }
}
