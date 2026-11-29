package com.gij072858.foodbox.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.domain.MotionLevel
import kotlin.math.abs

/*
 * 竖向数字滚轮：全软件唯一的数值选择方式。
 * 可见三行，中间行带淡墨底块；越靠近中线字越大，上下滑动吸附，点上下行直接选中。
 * 无加减号、无横滚、无输入模式。取值可为连续区间，也可为不等距档位（如保质期天数）。
 * [limit] 以上的数照常显示但为淡墨，停在其上时弹回 [limit]，用于「合计不超过 N」这类联动上限。
 */

private val WheelRow = 40.dp
private const val WheelVisible = 3
private const val CenterScale = 1.15f
private val WheelShape = RoundedCornerShape(8.dp)

/** 滚轮内的竖向滑动到头不再带动外层页面 */
private val KeepScroll = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        available.copy(x = 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        available.copy(x = 0f)
}

/** 连续区间写法 */
@Composable
fun NumberWheel(
    label: String,
    value: Int,
    range: IntRange,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    format: (Int) -> String = Int::toString,
    limit: Int = Int.MAX_VALUE,
) {
    val options = remember(range) { range.toList() }
    NumberWheel(label, value, options, onChange, modifier, enabled, format, limit)
}

/** 档位写法：[options] 升序；[value] 不在其中时停在最接近的一档 */
@Composable
fun NumberWheel(
    label: String,
    value: Int,
    options: List<Int>,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    format: (Int) -> String = Int::toString,
    limit: Int = Int.MAX_VALUE,
) {
    if (options.isEmpty()) return
    val colors = LocalFoodBoxColors.current
    val haptic = LocalHapticFeedback.current
    val motion = LocalMotionLevel.current
    fun nearest(target: Int) = options.indexOf(target).takeIf { it >= 0 }
        ?: options.indices.minBy { abs(options[it] - target) }
    val index = nearest(value)
    val list = rememberLazyListState(index)
    val fling = rememberSnapFlingBehavior(lazyListState = list)
    val currentOptions by rememberUpdatedState(options)
    val currentValue by rememberUpdatedState(value)
    val currentLimit by rememberUpdatedState(limit)
    val change by rememberUpdatedState(onChange)
    val centered by remember(list) {
        derivedStateOf {
            val info = list.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index ?: -1
        }
    }
    // 滑过每一格轻震一次
    LaunchedEffect(list) {
        var last = -1
        snapshotFlow { centered }.collect { now ->
            if (last >= 0 && now != last && list.isScrollInProgress) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            last = now
        }
    }
    // 松手吸附停稳后才提交；越过上限时弹回上限
    LaunchedEffect(list) {
        var scrolled = false
        snapshotFlow { list.isScrollInProgress }.collect { scrolling ->
            if (scrolled && !scrolling) {
                val landed = currentOptions.getOrNull(centered)
                if (landed != null) {
                    val allowed = currentOptions.lastOrNull { it <= currentLimit } ?: currentOptions.first()
                    val picked = if (landed > currentLimit) allowed else landed
                    if (picked != landed) {
                        val back = currentOptions.indexOf(picked)
                        if (motion == MotionLevel.Off) list.scrollToItem(back) else list.animateScrollToItem(back)
                    }
                    if (picked != currentValue) change(picked)
                }
            }
            scrolled = scrolling
        }
    }
    // 外部改值（点选、联动校正）时滚到对应行
    LaunchedEffect(index) {
        if (!list.isScrollInProgress && centered != index) {
            if (motion == MotionLevel.Off) list.scrollToItem(index) else list.animateScrollToItem(index)
        }
    }
    Column(
        modifier.graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FoodText(label, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(WheelRow * WheelVisible), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(WheelRow).clip(WheelShape).background(fieldFill()))
            LazyColumn(
                Modifier
                    .fillMaxSize()
                    .nestedScroll(KeepScroll)
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.12f),
                                0.34f to Color.Black,
                                0.66f to Color.Black,
                                1f to Color.Black.copy(alpha = 0.12f),
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .semantics {
                        contentDescription = label
                        stateDescription = format(options[index])
                    },
                state = list,
                flingBehavior = fling,
                userScrollEnabled = enabled,
                contentPadding = PaddingValues(vertical = WheelRow),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                itemsIndexed(options, key = { _, n -> n }) { i, n ->
                    val blocked = n > limit
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(WheelRow)
                            .springClickable(shape = WheelShape, enabled = enabled && i != index && !blocked) { change(n) },
                        contentAlignment = Alignment.Center,
                    ) {
                        FoodText(
                            format(n), TypeLevel.Title,
                            // 绘制阶段按与中线的距离连续缩放，滚动时不重组
                            Modifier.graphicsLayer {
                                if (motion == MotionLevel.Off) return@graphicsLayer
                                val info = list.layoutInfo
                                val item = info.visibleItemsInfo.firstOrNull { it.index == i } ?: return@graphicsLayer
                                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                                val distance = abs(item.offset + item.size / 2f - center) / item.size.coerceAtLeast(1)
                                val s = 1f + (CenterScale - 1f) * (1f - distance.coerceIn(0f, 1f))
                                scaleX = s
                                scaleY = s
                            },
                            color = when {
                                blocked -> colors.inkFaint
                                i == centered -> colors.ink
                                else -> colors.inkMuted
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** 一列滚轮的参数；多个并排时用 [NumberWheels] */
class WheelColumn(
    val label: String,
    val value: Int,
    val options: List<Int>,
    val enabled: Boolean = true,
    val format: (Int) -> String = Int::toString,
    val limit: Int = Int.MAX_VALUE,
    val onChange: (Int) -> Unit,
) {
    constructor(
        label: String,
        value: Int,
        range: IntRange,
        enabled: Boolean = true,
        format: (Int) -> String = Int::toString,
        limit: Int = Int.MAX_VALUE,
        onChange: (Int) -> Unit,
    ) : this(label, value, range.toList(), enabled, format, limit, onChange)
}

/** 多列滚轮等宽并排，如「用餐人数 / 临时客」「荤 / 素 / 汤」 */
@Composable
fun NumberWheels(vararg columns: WheelColumn, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        columns.forEach { c ->
            key(c.label) {
                NumberWheel(c.label, c.value, c.options, c.onChange, Modifier.weight(1f), c.enabled, c.format, c.limit)
            }
        }
    }
}
