package com.gij072858.foodbox.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
fun HorizontalNumberPicker(
    label: String,
    value: Int,
    minimum: Int,
    onChange: (Int) -> Unit,
    maximum: Int = Int.MAX_VALUE,
) {
    val colors = LocalFoodBoxColors.current
    val options = remember(minimum, maximum, value) {
        ((minimum..minOf(maximum, 12)).toList() + value).filter { it in minimum..maximum }.distinct().sorted()
    }
    if (options.isEmpty()) return
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    val index = options.indexOf(value).coerceAtLeast(0)
    val list = rememberLazyListState(index)
    val fling = rememberSnapFlingBehavior(lazyListState = list)
    val currentOptions by rememberUpdatedState(options)
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(list) {
        var dragged = false
        snapshotFlow { list.isScrollInProgress }.collect { scrolling ->
            if (dragged && !scrolling) {
                val info = list.layoutInfo
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
                val item = info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }
                item?.let { currentOptions.getOrNull(it.index) }?.let(change)
            }
            dragged = scrolling
        }
    }
    LaunchedEffect(index, editing) {
        if (!editing) list.scrollToItem(index)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FoodText(label, TypeLevel.Body, Modifier.weight(1f))
            IconTap(
                if (editing) FoodBoxIcons.Close else FoodBoxIcons.Edit,
                { editing = !editing; draft = value.toString() },
                Modifier.semantics { contentDescription = if (editing) "取消输入" else "输入${label}，当前 $value" },
            )
        }
        if (editing) {
            val number = draft.toIntOrNull()?.takeIf { it in minimum..maximum }
            Row(verticalAlignment = Alignment.CenterVertically) {
                InputBox(draft, { draft = it.filter(Char::isDigit).take(10) }, label, Modifier.weight(1f), numeric = true)
                TextTap("确定", { if (number != null) { onChange(number); editing = false } }, enabled = number != null)
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cell = (maxOf(54.dp, (value.toString().length * 9 + 14).dp) *
                    LocalDensity.current.fontScale).coerceAtMost(maxWidth)
                val inset = ((maxWidth - cell) / 2).coerceAtLeast(0.dp)
                val shape = RoundedCornerShape(12.dp)
                Box(Modifier.align(Alignment.Center).size(cell, 46.dp).clip(shape).background(fieldFill()))
                LazyRow(
                    Modifier.fillMaxWidth(), state = list, flingBehavior = fling,
                    contentPadding = PaddingValues(horizontal = inset),
                ) {
                    itemsIndexed(options, key = { _, amount -> amount }) { i, amount ->
                        Box(
                            Modifier.width(cell).heightIn(min = 46.dp)
                                .semantics { selected = i == index; contentDescription = "$label $amount" }
                                .springClickable(shape = shape) {
                                    if (i == index) { draft = value.toString(); editing = true }
                                    else onChange(amount)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            FoodText(amount.toString(), TypeLevel.Body,
                                color = if (i == index) colors.ink else colors.inkMuted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
