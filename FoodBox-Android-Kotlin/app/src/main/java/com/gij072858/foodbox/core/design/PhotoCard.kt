package com.gij072858.foodbox.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/**
 * 照片叠卡：一张主图铺底，至多两张小卡沿对角线错位叠放，像一叠正在翻的相片。
 * 底部黑渐变压白字。[reverse] 控制倾斜方向，用来让两张卡成对。
 */
@Composable
fun PhotoCard(
    images: List<String>,
    title: String,
    caption: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp,
    reverse: Boolean = false,
) {
    val colors = LocalFoodBoxColors.current
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(colors.hairline)
            .springClickable(shape = shape, onClick = onClick),
    ) {
        images.firstOrNull()?.let { Photo(it, Modifier.fillMaxSize()) }
        val sign = if (reverse) -1f else 1f
        images.drop(1).take(2).forEachIndexed { i, uri ->
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = (16 + i * 12).dp, end = (12 + i * 9).dp)
                    .fillMaxWidth(0.54f)
                    .fillMaxHeight(0.40f)
                    .graphicsLayer { rotationZ = sign * (4f + i * 5f) }
                    .shadow(8.dp, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
            ) {
                Photo(uri, Modifier.fillMaxSize())
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.42f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.62f),
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
        ) {
            FoodText(title, TypeLevel.Title, color = Color.White, maxLines = 1)
            if (caption.isNotEmpty()) FoodText(caption, TypeLevel.Meta, color = Color.White.copy(alpha = 0.78f), maxLines = 1)
        }
    }
}

@Composable
private fun Photo(uri: String, modifier: Modifier) {
    AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}
