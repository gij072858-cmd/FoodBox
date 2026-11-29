package com.gij072858.foodbox.feature.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.GlassIconCapsule
import com.gij072858.foodbox.core.design.GlassIconTab
import com.gij072858.foodbox.core.design.LocalMotionLevel

/**
 * 底部悬浮导航复用通用图标胶囊，只在此处理整条下沉隐藏。
 */
@Composable
fun FloatingNavCapsule(
    tabs: List<MainTab>,
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    queueDot: Boolean,
    shown: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = LocalMotionLevel.current
    val sink by animateFloatAsState(
        targetValue = if (shown) 0f else 1f,
        animationSpec = FoodBoxMotion.spatial(motion),
        label = "capsuleSink",
    )
    GlassIconCapsule(
        items = tabs.map { GlassIconTab(it.icon, it.label, it == MainTab.Schedule && queueDot) },
        selectedIndex = tabs.indexOf(selected).coerceAtLeast(0),
        onSelect = { onSelect(tabs[it]) },
        modifier = modifier.graphicsLayer {
            translationY = sink * (size.height + 96.dp.toPx())
            alpha = 1f - sink * 0.6f
        },
    )
}
