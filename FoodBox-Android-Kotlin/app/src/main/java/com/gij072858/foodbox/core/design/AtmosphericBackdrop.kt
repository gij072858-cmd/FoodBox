package com.gij072858.foodbox.core.design

import android.graphics.RuntimeShader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.lerp
import com.gij072858.foodbox.core.domain.MotionLevel

/**
 * 弥散底色 AGSL：三个低饱和光斑按高斯权重叠在基底上，静态抖动防色带。
 * - resolution：画布像素尺寸
 * - time：秒，缓慢呼吸；关闭档冻结
 * - focus：0..1，一级 Tab 位置，经弹簧驱动光斑重心漂移
 * - c0 / c1 / c2 / base：光斑三色与基底
 */
const val ATMOSPHERE_AGSL = """
uniform float2 resolution;
uniform float time;
uniform float focus;
uniform half4 c0;
uniform half4 c1;
uniform half4 c2;
uniform half4 base;

float hash(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

float blob(float2 p, float2 center, float spread) {
    float2 d = p - center;
    return exp(-dot(d, d) * spread);
}

half4 main(float2 coord) {
    float aspect = resolution.x / resolution.y;
    float2 uv = coord / resolution;
    float2 p = float2(uv.x * aspect, uv.y);
    float t = time;
    float f = focus;

    float2 a = float2((0.18 + 0.30 * f) * aspect + 0.05 * sin(t * 0.21), 0.16 + 0.05 * cos(t * 0.17));
    float2 b = float2((0.88 - 0.34 * f) * aspect + 0.06 * cos(t * 0.19), 0.46 + 0.06 * sin(t * 0.23 + f));
    float2 c = float2((0.30 + 0.22 * f) * aspect + 0.05 * sin(t * 0.15 + 1.3), 0.86 - 0.08 * f + 0.04 * cos(t * 0.20));

    half3 col = base.rgb;
    col = mix(col, c0.rgb, half(blob(p, a, 3.0)));
    col = mix(col, c1.rgb, half(0.92 * blob(p, b, 2.4)));
    col = mix(col, c2.rgb, half(0.90 * blob(p, c, 2.8)));

    float dither = (hash(coord) - 0.5) / 255.0;
    return half4(col + half(dither), 1.0);
}
"""

/**
 * 全屏弥散底色。[focusIndex] 为当前一级 Tab 的位置，切换时光斑重心以低刚度弹簧漂移；
 * [paletteIndex] 为该 Tab 固有的调色板序号（与位置无关，关闭仓库时不错位），颜色同样弹簧插值。
 * 只在绘制阶段读取动画值，不触发重组。
 */
@Composable
fun AtmosphericBackdrop(
    focusIndex: Int,
    tabCount: Int,
    modifier: Modifier = Modifier,
    paletteIndex: Int = focusIndex,
) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val shader = remember { RuntimeShader(ATMOSPHERE_AGSL) }
    val brush = remember(shader) { ShaderBrush(shader) }

    val target = if (tabCount <= 1) 0f else focusIndex.toFloat() / (tabCount - 1)
    val focus by animateFloatAsState(
        targetValue = target,
        animationSpec = if (motion == MotionLevel.Off) snap() else spring(dampingRatio = 0.9f, stiffness = 40f),
        label = "atmosphereFocus",
    )

    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motion) {
        if (motion == MotionLevel.Off) return@LaunchedEffect
        val speed = if (motion == MotionLevel.Lite) 0.4f else 1f
        var last = -1L
        while (true) {
            withFrameMillis { now ->
                if (last >= 0) time.floatValue += (now - last) / 1000f * speed
                last = now
            }
        }
    }

    val palettes = colors.palettes
    val palette by animateFloatAsState(
        targetValue = paletteIndex.toFloat(),
        animationSpec = if (motion == MotionLevel.Off) snap() else spring(dampingRatio = 1f, stiffness = 60f),
        label = "atmospherePalette",
    )
    Spacer(
        modifier
            .fillMaxSize()
            .drawBehind {
                // 每个 Tab 一组色：按弹簧位置在相邻两组间插值，只在绘制阶段计算
                val pos = palette.coerceIn(0f, (palettes.size - 1).toFloat())
                val lo = pos.toInt().coerceAtMost(palettes.size - 1)
                val hi = (lo + 1).coerceAtMost(palettes.size - 1)
                val t = pos - lo
                val from = palettes[lo]
                val to = palettes[hi]
                shader.setFloatUniform("resolution", size.width, size.height)
                shader.setFloatUniform("time", time.floatValue)
                shader.setFloatUniform("focus", focus)
                shader.setColor("c0", lerp(from[0], to[0], t))
                shader.setColor("c1", lerp(from[1], to[1], t))
                shader.setColor("c2", lerp(from[2], to[2], t))
                shader.setColor("base", lerp(from[3], to[3], t))
                drawRect(brush)
            },
    )
}

private fun RuntimeShader.setColor(name: String, c: Color) = setFloatUniform(name, c.red, c.green, c.blue, c.alpha)
