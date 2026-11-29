package com.gij072858.foodbox.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 液态玻璃主操作胶囊；页内使用，采样环境光背景源 */
@Composable
fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    enabled: Boolean = true,
) {
    val colors = LocalFoodBoxColors.current
    val fg = if (enabled) colors.ink else colors.inkFaint
    LiquidGlassSurface(
        modifier = modifier
            .height(52.dp)
            .springClickable(shape = CircleShape, haptic = Haptic.Strong, enabled = enabled, onClick = onClick),
        backdrop = LocalAmbientBackdrop.current,
    ) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                FoodIcon(icon, size = 18.dp, tint = fg)
                Spacer(Modifier.width(8.dp))
            }
            FoodText(label, TypeLevel.Body, color = fg, maxLines = 1)
        }
    }
}

/** 弹层内的主操作：高对比实心胶囊，弹层本身已是玻璃，不再叠玻璃 */
@Composable
fun SolidButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = LocalFoodBoxColors.current
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(if (enabled) colors.indicator else colors.hairline)
            .springClickable(shape = CircleShape, haptic = Haptic.Strong, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodText(label, TypeLevel.Body, color = if (enabled) colors.onIndicator else colors.inkFaint, maxLines = 1)
    }
}

/** 页内毛玻璃短条，用于编辑器保存条等次一级的悬浮操作 */
@Composable
fun FrostedButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FrostedGlassSurface(
        modifier = modifier
            .height(52.dp)
            .springClickable(shape = CircleShape, haptic = Haptic.Strong, onClick = onClick),
        shape = CircleShape,
        backdrop = LocalAmbientBackdrop.current,
        contentAlignment = Alignment.Center,
    ) {
        FoodText(label, TypeLevel.Body, modifier = Modifier.padding(horizontal = 40.dp), maxLines = 1)
    }
}

/** 页内液态玻璃圆钮 */
@Composable
fun GlassCircle(
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    label: String = "",
    enabled: Boolean = true,
) {
    LiquidGlassSurface(
        modifier = modifier
            .size(52.dp)
            .semantics { role = Role.Button; if (label.isNotEmpty()) contentDescription = label }
            .springClickable(shape = CircleShape, haptic = Haptic.Strong, enabled = enabled, onClick = onClick),
        backdrop = LocalAmbientBackdrop.current,
    ) {
        FoodIcon(icon, size = 22.dp, tint = if (enabled) tint else LocalFoodBoxColors.current.inkFaint)
    }
}

/** 页底悬浮条的位置：居中、让出导航条 */
@Composable
fun BoxScope.BottomFloat(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 纯文字短钮，44dp 触控高度 */
@Composable
fun TextTap(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    level: TypeLevel = TypeLevel.Body,
    haptic: Haptic = Haptic.Light,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .springClickable(haptic = haptic, enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        FoodText(label, level, color = color, maxLines = 1)
    }
}
