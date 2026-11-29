package com.gij072858.foodbox.core.design

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import com.gij072858.foodbox.core.domain.MotionLevel

/** 当前动效档位，由 [FoodBoxTheme] 提供 */
val LocalMotionLevel = staticCompositionLocalOf { MotionLevel.Full }

/** 系统开启「移除动画」时强制关闭 */
@Composable
fun resolveMotion(pref: MotionLevel): MotionLevel {
    val context = LocalContext.current
    val scale = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
    return if (scale == 0f) MotionLevel.Off else pref
}

enum class Haptic { Light, Strong }

object FoodBoxMotion {
    const val PRESS_SCALE = 0.96f

    /** 按压回弹 */
    fun <T> press(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.72f, stiffness = 600f)

    /** 位移与尺寸：完整档轻微过冲，减弱档临界阻尼，关闭档瞬切 */
    fun <T> spatial(level: MotionLevel): FiniteAnimationSpec<T> = when (level) {
        MotionLevel.Full -> spring(dampingRatio = 0.78f, stiffness = 380f)
        MotionLevel.Lite -> spring(dampingRatio = 1f, stiffness = 700f)
        MotionLevel.Off -> snap()
    }

    fun offsetSpec(level: MotionLevel): FiniteAnimationSpec<IntOffset> = when (level) {
        MotionLevel.Full -> spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
        MotionLevel.Lite -> spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)
        MotionLevel.Off -> snap()
    }

    fun alphaSpec(level: MotionLevel): FiniteAnimationSpec<Float> =
        if (level == MotionLevel.Off) snap() else spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium)

    /** 一级 Tab 间横向推入；[forward] 为向右切 */
    fun tabEnter(level: MotionLevel, forward: Boolean): EnterTransition =
        slideInHorizontally(offsetSpec(level)) { w -> if (forward) w / 5 else -w / 5 } + fadeIn(alphaSpec(level))

    fun tabExit(level: MotionLevel, forward: Boolean): ExitTransition =
        slideOutHorizontally(offsetSpec(level)) { w -> if (forward) -w / 5 else w / 5 } + fadeOut(alphaSpec(level))

    /** 页内分段的内容横向换页，分段本身留在原位。 */
    fun tabSlide(level: MotionLevel, forward: Boolean): ContentTransform {
        if (level == MotionLevel.Off) return EnterTransition.None togetherWith ExitTransition.None
        return slideInHorizontally(offsetSpec(level)) { if (forward) it else -it } togetherWith
            slideOutHorizontally(offsetSpec(level)) { if (forward) -it else it }
    }

    /** 二级页纵向推入与退场 */
    fun pushEnter(level: MotionLevel): EnterTransition =
        slideInVertically(offsetSpec(level)) { h -> h / 6 } + fadeIn(alphaSpec(level))

    fun pushExit(level: MotionLevel): ExitTransition =
        slideOutVertically(offsetSpec(level)) { h -> h / 6 } + fadeOut(alphaSpec(level))

    /** 被覆盖的下层轻微后退 */
    fun coveredExit(level: MotionLevel): ExitTransition =
        slideOutVertically(offsetSpec(level)) { h -> -h / 24 } + fadeOut(alphaSpec(level))

    fun uncoveredEnter(level: MotionLevel): EnterTransition =
        slideInVertically(offsetSpec(level)) { h -> -h / 24 } + fadeIn(alphaSpec(level))
}

/**
 * 统一点击入口：按下弹簧缩到 0.96，抬起回弹；点击给分级触感；
 * 按压点叠一层白色径向高光，裁在 [shape] 内。关闭档不缩放、不发光，只保留触感。
 */
@Composable
fun Modifier.springClickable(
    shape: Shape = RectangleShape,
    haptic: Haptic = Haptic.Light,
    enabled: Boolean = true,
    /** 长按动作；给强触感 */
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val level = LocalMotionLevel.current
    val feedback = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var pressAt by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Press) pressAt = it.pressPosition }
    }
    val animate = level != MotionLevel.Off
    val scale by animateFloatAsState(
        targetValue = if (pressed && animate) FoodBoxMotion.PRESS_SCALE else 1f,
        animationSpec = FoodBoxMotion.press(),
        label = "pressScale",
    )
    val glow by animateFloatAsState(
        targetValue = if (pressed && animate) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
        label = "pressGlow",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            drawContent()
            if (glow > 0.01f && pressAt.isSpecified) {
                val radius = size.maxDimension * 0.75f
                val clip = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithContent)) }
                clipPath(clip) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.26f * glow), Color.Transparent),
                            center = pressAt,
                            radius = radius,
                        ),
                        radius = radius,
                        center = pressAt,
                    )
                }
            }
        }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick?.let { long ->
                {
                    feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    long()
                }
            },
        ) {
            feedback.performHapticFeedback(
                if (haptic == Haptic.Strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
            )
            onClick()
        }
}
