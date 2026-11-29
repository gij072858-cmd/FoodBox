package com.gij072858.foodbox.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 当前弥散底色的基底色；壳按选中 Tab 提供，遮罩与照片渐变据此融进背景 */
val LocalBackdropBase = staticCompositionLocalOf { Color.Unspecified }

/** 取当前基底色；壳未提供时退回第一组调色板 */
@Composable
fun backdropBase(): Color {
    val c = LocalBackdropBase.current
    return if (c == Color.Unspecified) LocalFoodBoxColors.current.palettes.first()[3] else c
}

/** 当前 Tab 的主光斑色；壳在切 Tab 时以弹簧渐变提供，滑块与选中透镜据此着色 */
val LocalPillTone = compositionLocalOf { Color.Unspecified }

/** 滑块填充：主光斑色略混白，和页面底色同调；壳未提供时退回 [FoodBoxColors.pill] */
@Composable
fun pillFill(): Color {
    val colors = LocalFoodBoxColors.current
    val tone = LocalPillTone.current
    if (tone == Color.Unspecified) return colors.pill
    return if (colors.isDark) {
        lerp(tone, Color.White, 0.14f).copy(alpha = 0.92f)
    } else {
        lerp(tone, Color.White, 0.18f).copy(alpha = 0.92f)
    }
}

/** 滑块亮边 */
@Composable
fun pillEdge(): Color {
    val colors = LocalFoodBoxColors.current
    if (LocalPillTone.current == Color.Unspecified) return colors.pillEdge
    return Color.White.copy(alpha = if (colors.isDark) 0.20f else 0.70f)
}

/**
 * 顶部渐隐遮罩：状态栏高 + [extra]。
 * 原样铺出环境光层（只有弥散底色）在此处的画面，再用竖向渐变做 DstIn 遮罩，
 * 顶部与光斑完全同色，不再出现纯基底色的白条。
 * 盖在列表之上、按钮之下；[alpha] 在绘制阶段读取，滚动时不重组。
 */
@Composable
fun TopFade(modifier: Modifier = Modifier, extra: Dp = 24.dp, alpha: () -> Float = { 1f }) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val backdrop = LocalAmbientBackdrop.current
    val statusStop = (top.value / (top + extra).value.coerceAtLeast(1f)).coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(top + extra)
            .graphicsLayer {
                this.alpha = alpha().coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black,
                        statusStop to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            .ambientFill(backdrop),
    )
}
