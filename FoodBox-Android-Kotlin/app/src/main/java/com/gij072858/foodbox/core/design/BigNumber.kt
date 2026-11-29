package com.gij072858.foodbox.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun IndexNumber(value: String, modifier: Modifier = Modifier) {
    BasicText(value, modifier, style = LocalFoodBoxType.current.title.copy(
        color = LocalFoodBoxColors.current.accent, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum",
    ), maxLines = 1)
}

/** 核心大数字：最粗一档等宽数字 + 可选单位小字，底部对齐 */
@Composable
fun BigNumber(
    value: String,
    modifier: Modifier = Modifier,
    unit: String = "",
    color: Color = Color.Unspecified,
) {
    val colors = LocalFoodBoxColors.current
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        BasicText(value, style = LocalFoodBoxType.current.display.copy(
            color = if (color == Color.Unspecified) colors.ink else color,
            fontWeight = FontWeight.Black, fontFeatureSettings = "tnum",
        ), maxLines = 1)
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            FoodText(unit, TypeLevel.Meta, Modifier.padding(bottom = 5.dp), color = colors.inkMuted, maxLines = 1)
        }
    }
}
