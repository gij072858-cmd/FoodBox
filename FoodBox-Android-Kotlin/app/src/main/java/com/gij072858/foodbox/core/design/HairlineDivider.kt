package com.gij072858.foodbox.core.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class HairlineStyle { Solid, Fade }

/** 0.5dp 细分割线；Fade 两端透明、中间低透明墨色，用来代替卡片切分层级 */
@Composable
fun HairlineDivider(
    modifier: Modifier = Modifier,
    style: HairlineStyle = HairlineStyle.Fade,
) {
    val color = LocalFoodBoxColors.current.hairline
    Canvas(modifier.fillMaxWidth().height(0.5.dp)) {
        val y = size.height / 2f
        when (style) {
            HairlineStyle.Solid -> drawLine(color, Offset(0f, y), Offset(size.width, y), size.height)
            HairlineStyle.Fade -> drawLine(
                brush = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.18f to color,
                    0.82f to color,
                    1f to Color.Transparent,
                ),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = size.height,
            )
        }
    }
}
