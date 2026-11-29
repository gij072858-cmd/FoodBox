package com.gij072858.foodbox.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage

/** 详情头图融进页面底色；视差只在绘制阶段读取滚动位置。 */
@Composable
fun DetailHero(
    image: String?,
    mark: String,
    height: Dp,
    offset: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalFoodBoxColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0.6f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shift = offset().coerceIn(0f, size.height)
                    translationY = shift * 0.5f
                    val scale = 1f + 0.08f * shift / size.height.coerceAtLeast(1f)
                    scaleX = scale
                    scaleY = scale
                }
                .background(colors.hairline),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                FoodText(mark, TypeLevel.Display, color = colors.inkFaint)
            }
        }
    }
}
