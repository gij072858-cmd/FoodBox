package com.gij072858.foodbox.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 一段：主文字 + 可选的小号数量 */
data class Segment(val label: String, val count: String = "")

/**
 * 无容器文字分段：选中项加粗墨色，未选浅墨；下方墨色细线弹簧跟随。
 * 超宽时横向滚动，选中项自动滚进可视区。[selected] 为 -1 时不显示细线。
 */
@Composable
fun TextTabs(
    segments: List<Segment>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    // 每段中心 x（px）
    val cx = remember { mutableStateMapOf<Int, Float>() }
    val xs = remember { mutableStateMapOf<Int, Float>() }
    val ws = remember { mutableStateMapOf<Int, Float>() }

    val dot = 4.dp
    val target = with(density) { ((cx[selected] ?: 0f)).toDp() } - dot / 2
    val dotX by animateDpAsState(target, FoodBoxMotion.spatial(motion), label = "tabDot")

    LaunchedEffect(selected, xs[selected]) {
        val px = xs[selected] ?: return@LaunchedEffect
        val pw = ws[selected] ?: 0f
        val view = scroll.viewportSize.toFloat()
        if (view <= 0f) return@LaunchedEffect
        val left = scroll.value.toFloat()
        if (px < left) scroll.animateScrollTo(px.toInt()) else if (px + pw > left + view) scroll.animateScrollTo((px + pw - view).toInt())
    }

    val type = LocalFoodBoxType.current
    val textStyle = if (compact) type.body else type.title

    Box(modifier.horizontalScroll(scroll)) {
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                segments.forEachIndexed { i, s ->
                    val on = i == selected
                    val fg by animateColorAsState(
                        if (on) colors.ink else colors.inkFaint,
                        spring(dampingRatio = 1f, stiffness = 600f),
                        label = "tabFg",
                    )
                    Row(
                        Modifier
                            .onGloballyPositioned {
                                val x = it.positionInParent().x
                                xs[i] = x
                                ws[i] = it.size.width.toFloat()
                                cx[i] = x + it.size.width / 2f
                            }
                            .springClickable(shape = CircleShape) { onSelect(i) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        BasicText(
                            text = s.label,
                            style = textStyle.copy(
                                color = fg,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                        if (s.count.isNotEmpty()) {
                            Spacer(Modifier.width(2.dp))
                            FoodText(s.count, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
                        }
                    }
                }
            }
            // 选中下方 2dp 墨色细线，宽 14dp，弹簧跟随；不再用番茄红圆点
            Box(Modifier.height(dot + 2.dp)) {
                if (selected in segments.indices && cx[selected] != null) {
                    Box(
                        Modifier
                            .offset(x = dotX - 5.dp, y = 2.dp)
                            .width(14.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(colors.ink),
                    )
                }
            }
        }
    }
}

/** 字符串版快捷入口；与 Segment 版擦除后同签名，JVM 名另起 */
@JvmName("TextTabsOfStrings")
@Composable
fun TextTabs(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) = TextTabs(options.map { Segment(it) }, selected, onSelect, modifier, compact)

/** 无底图标开关：激活时番茄红图标 + 浅番茄圆底，未激活为次墨色 */
@Composable
fun AccentToggle(icon: Int, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val colors = LocalFoodBoxColors.current
    val tint by animateColorAsState(
        if (on) colors.accent else colors.inkMuted,
        spring(dampingRatio = 1f, stiffness = 600f),
        label = "toggleTint",
    )
    val bg by animateColorAsState(
        if (on) colors.accentSoft else colors.accentSoft.copy(alpha = 0f),
        spring(dampingRatio = 1f, stiffness = 600f),
        label = "toggleBg",
    )
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .springClickable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodIcon(icon, size = 20.dp, tint = tint)
    }
}
