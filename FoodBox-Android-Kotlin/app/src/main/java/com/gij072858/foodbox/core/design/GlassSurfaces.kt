package com.gij072858.foodbox.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/*
 * 材质分层（照 scnu ScnuRoot 的做法，玻璃库为 Kyant0/AndroidLiquidGlass backdrop 2.0.1）：
 *
 * 根部录两个背景源：
 * - [LocalAmbientBackdrop]：只录弥散底色。页面内部的玻璃（粘性顶栏等）取它，不能取自己所在的图层。
 * - [LocalContentBackdrop]：录底色 + 页面内容。录制层之外的悬浮层（底栏、顶栏胶囊、弹层、轻提示）取它。
 *
 * 模糊与折射只作用在采样到的背景上；玻璃的子节点（图标、文字）画在背景之上，保持锐利。
 */

val LocalAmbientBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }
val LocalContentBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }

object GlassDefaults {
    val LiquidBlur: Dp = 8.dp
    val RefractionHeight: Dp = 24.dp
    val RefractionAmount: Dp = 24.dp
    val FrostBlur: Dp = 24.dp
    val LiquidHighlight: Dp = 0.75.dp
    val FrostHighlight: Dp = 0.5.dp
}

/**
 * 液态折射玻璃：vibrancy + 高斯模糊 + 圆角 SDF 透镜折射（带色散），
 * 0.75dp 菲涅耳高光，柔和投影，再叠玻璃色。用于底栏、行动胶囊、计时胶囊。
 * 透镜要求真实圆角，[shape] 只能是圆角形状。
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: CornerBasedShape = CircleShape,
    backdrop: Backdrop = LocalContentBackdrop.current,
    tint: Color = LocalFoodBoxColors.current.glassTint,
    contentAlignment: Alignment = Alignment.Center,
    effectScale: Float = 1f,
    shadow: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(GlassDefaults.LiquidBlur.toPx() * effectScale)
                // 位置参数：refractionHeight, refractionAmount, depthEffect, chromaticAberration
                lens(
                    GlassDefaults.RefractionHeight.toPx() * effectScale,
                    GlassDefaults.RefractionAmount.toPx() * effectScale,
                    false,
                    true,
                )
            },
            highlight = { Highlight.Default.copy(width = GlassDefaults.LiquidHighlight) },
            shadow = if (shadow) { { Shadow.Default.copy(alpha = Shadow.Default.alpha * 0.7f) } } else null,
            onDrawSurface = { drawRect(tint) },
        ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * 毛玻璃：vibrancy + 24dp 模糊 + 叠色 + 0.5dp 亮边，无折射。
 * 用于粘性顶栏、BottomSheet、弹窗、筛选菜单、轻提示。
 */
@Composable
fun FrostedGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
    backdrop: Backdrop = LocalContentBackdrop.current,
    tint: Color = LocalFoodBoxColors.current.glassTint,
    blurRadius: Dp = GlassDefaults.FrostBlur,
    shadow: Boolean = true,
    edgeWidth: Dp = GlassDefaults.FrostHighlight,
    /** 弹层遮罩强度 0..1；先压暗采样到的背景再模糊，面板不会比四周亮一截 */
    dim: (() -> Float)? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    val scrim = LocalFoodBoxColors.current.scrim
    Box(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(blurRadius.toPx())
            },
            onDrawBackdrop = { drawBackdrop ->
                drawBackdrop()
                if (dim != null) drawRect(scrim.copy(alpha = scrim.alpha * dim()))
            },
            highlight = if (edgeWidth > 0.dp) {
                { Highlight.Plain.copy(width = edgeWidth) }
            } else {
                null
            },
            shadow = if (shadow) {
                { Shadow.Default.copy(alpha = Shadow.Default.alpha * 0.5f) }
            } else {
                null
            },
            onDrawSurface = { drawRect(tint) },
        ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/** 原样铺出背景源在本元素位置上的画面，不加效果；按窗口坐标对齐 */
fun Modifier.ambientFill(backdrop: Backdrop): Modifier =
    drawPlainBackdrop(backdrop = backdrop, shape = { RectangleShape }, effects = {})
