package com.gij072858.foodbox.feature.pantry

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FormGap
import com.gij072858.foodbox.core.design.FormLabel
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.IconTap
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.Haptic
import com.gij072858.foodbox.core.design.InputBox
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.NumberBox
import com.gij072858.foodbox.core.design.NumberWheels
import com.gij072858.foodbox.core.design.SlideSegment
import com.gij072858.foodbox.core.design.SoftButton
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.WheelColumn
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.trimFloat
import com.gij072858.foodbox.core.service.pantry.PantryRules
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private val levels = listOf(GranularLevel.Plenty, GranularLevel.Some, GranularLevel.Low)
private enum class StockField { Date, Shelf }
private data class StockDates(val storedAt: Long?, val shelfDays: Int?)
private const val StockDateYearCount = 5
private val stockDateLabel = DateTimeFormatter.ofPattern("uuuu年M月d日")

/**
 * 食材库存浮窗：计量方式、数量和库存操作。
 * 分段先改本地选中态再写库，滑块立刻弹簧滑动，不等数据库回流。
 */
@Composable
fun ItemQuantitySheet(vm: PantryViewModel, itemId: Long, onClose: () -> Unit) {
    val items by vm.inventory.collectAsStateWithLifecycle()
    val item = remember(items, itemId) { items?.firstOrNull { it.id == itemId } } ?: return
    key(item.id) {
        Column(Modifier.fillMaxWidth().imePadding().heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            ItemQuantityContent(vm, item, onClose)
        }
    }
}

@Composable
private fun ItemQuantityContent(vm: PantryViewModel, item: Item, onClose: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val now = System.currentTimeMillis() / 1000
    val expiry = PantryRules.expiryLabel(item, now)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Thumb(vm.imageFor(item), Modifier.size(64.dp), corner = 16.dp, mark = item.name.take(1))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            FoodText(item.name, TypeLevel.Title, maxLines = 1)
            val meta = listOf(item.category, PantryRules.storageLabel(item.storageLocation))
                .filter { it.isNotEmpty() }
                .joinToString(" · ")
            FoodText(meta, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
            if (expiry.isNotEmpty()) FoodText(expiry, TypeLevel.Meta,
                color = colors.pantryExpiryColor(PantryRules.expiryFilter(item, now)), maxLines = 1)
        }
    }
    Spacer(Modifier.height(24.dp))

    val precise = item.quantityMode == QuantityMode.Precise
    var mode by remember(item.id) { mutableIntStateOf(if (precise) 1 else 0) }
    LaunchedEffect(precise) { mode = if (precise) 1 else 0 }
    FormLabel("计量方式")
    SlideSegment(listOf("档位", "精确"), mode, { i ->
        mode = i
        vm.setMode(item.id, i == 1)
    }, compact = true)
    Spacer(Modifier.height(20.dp))

    AnimatedContent(
        targetState = mode == 1,
        transitionSpec = { fadeIn() togetherWith fadeOut() using SizeTransform(clip = false) },
        label = "qtyMode",
    ) { exact ->
        Column(Modifier.fillMaxWidth()) {
            if (exact) {
                PreciseQuantity(vm, item.id, item.quantity ?: 0.0, item.unit, item.isDepleted) { delta ->
                    vm.stepQuantity(item.id, delta)
                }
            } else {
                val stored = levels.indexOf(item.granularLevel).let { if (it < 0) 1 else it }
                var level by remember(item.id) { mutableIntStateOf(stored) }
                LaunchedEffect(stored) { level = stored }
                FormLabel("还剩多少")
                SlideSegment(listOf("充足", "还有一些", "快没了"), level, { i ->
                    level = i
                    vm.setLevel(item.id, levels[i])
                })
            }
        }
    }

    FormGap()
    HairlineDivider()
    FormGap()
    StorageDateFields(item) { storedAt, days -> vm.setStorageDates(item.id, storedAt, days) }
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton(
            if (item.isDepleted) "恢复在库" else "标记用完",
            {
                vm.setDepleted(item.id, !item.isDepleted)
                onClose()
            },
            Modifier.weight(1f),
        )
        SoftButton(
            "移出仓库",
            {
                vm.remove(item.id)
                onClose()
            },
            Modifier.weight(1f),
            color = colors.danger,
        )
    }
}

@Composable
private fun StorageDateFields(item: Item, onSave: (Long?, Int?) -> Unit) {
    val colors = LocalFoodBoxColors.current
    val focus = LocalFocusManager.current
    val motion = LocalMotionLevel.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val earliest = LocalDate.of(today.year - StockDateYearCount + 1, 1, 1)
    val original = remember(item.storedAt, zone) {
        item.storedAt?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() }
    }
    val shelfText = item.shelfLifeDays?.toString().orEmpty()
    var stored by remember(original) { mutableStateOf(original) }
    var shelf by remember(shelfText) { mutableStateOf(shelfText) }
    var error by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<StockField?>(null) }
    var submitted by remember { mutableStateOf<StockDates?>(null) }
    var confirmation by remember { mutableIntStateOf(0) }
    LaunchedEffect(item.storedAt, item.shelfLifeDays, submitted) {
        if (submitted == StockDates(item.storedAt, item.shelfLifeDays)) {
            submitted = null
            confirmation++
        }
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StockValue("入库日期", stored?.format(stockDateLabel) ?: "未设置", editing == StockField.Date, Modifier.weight(2f)) {
            focus.clearFocus()
            editing = if (editing == StockField.Date) null else StockField.Date
            if (editing == StockField.Date && stored == null) stored = today
            error = ""
        }
        val daysText = shelf.trim().toIntOrNull()?.takeIf { it > 0 }?.let { "$it 天" } ?: "不设"
        StockValue("保质期", daysText, editing == StockField.Shelf, Modifier.weight(1f)) {
            editing = if (editing == StockField.Shelf) null else StockField.Shelf
            if (editing == null) focus.clearFocus()
            error = ""
        }
        StockSaveCheck(
            enabled = stored != original || shelf.trim() != shelfText,
            confirmation = confirmation,
            onClick = {
                val days = shelf.trim().let { if (it.isEmpty()) 0 else it.toIntOrNull() }
                val storedAt = if (stored == original) item.storedAt else stored?.atStartOfDay(zone)?.toEpochSecond()
                error = when {
                    days == null || days < 0 -> "保质期请输入整数天数"
                    days > 0 && storedAt == null -> "请选择入库日期"
                    else -> ""
                }
                if (error.isEmpty()) {
                    focus.clearFocus()
                    editing = null
                    val savedDays = days?.takeIf { it > 0 }
                    shelf = savedDays?.toString().orEmpty()
                    submitted = StockDates(storedAt, savedDays)
                    onSave(storedAt, savedDays)
                }
            },
        )
    }
    if (error.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        FoodText(error, TypeLevel.Meta, color = colors.danger)
    }
    AnimatedVisibility(
        visible = editing == StockField.Date,
        enter = expandVertically(FoodBoxMotion.spatial(motion)),
        exit = shrinkVertically(FoodBoxMotion.spatial(motion)),
    ) {
        val selection = (stored ?: today).coerceIn(earliest, today)
        StockDateWheels(selection, earliest, today) { edit ->
            stored = edit((stored ?: today).coerceIn(earliest, today)).coerceIn(earliest, today)
            error = ""
        }
    }
    AnimatedVisibility(
        visible = editing == StockField.Shelf,
        enter = expandVertically(FoodBoxMotion.spatial(motion)),
        exit = shrinkVertically(FoodBoxMotion.spatial(motion)),
    ) {
        InputBox(
            shelf, { shelf = it; error = "" }, "不设", Modifier.fillMaxWidth(),
            numeric = true, suffix = "天", requestFocus = editing == StockField.Shelf,
        )
    }
}

@Composable
private fun StockValue(label: String, value: String, expanded: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Column(
        modifier.heightIn(min = 48.dp)
            .semantics {
                role = Role.Button
                stateDescription = if (expanded) "已展开" else "已收起"
            }
            .springClickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
    ) {
        FoodText(label, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        FoodText(value, TypeLevel.Title, maxLines = 2)
    }
}

@Composable
private fun StockSaveCheck(enabled: Boolean, confirmation: Int, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val scale = remember { Animatable(1f) }
    var confirming by remember { mutableStateOf(false) }
    val tint by animateColorAsState(
        when {
            confirming -> colors.ok
            enabled -> colors.ink
            else -> colors.inkFaint
        },
        FoodBoxMotion.spatial(motion),
        label = "stockSaveTint",
    )
    LaunchedEffect(confirmation) {
        if (confirmation == 0 || motion == MotionLevel.Off) return@LaunchedEffect
        confirming = true
        try {
            scale.animateTo(1.35f, tween(110))
            scale.animateTo(1f, FoodBoxMotion.spatial(motion))
            delay(180)
        } finally {
            confirming = false
        }
    }
    Box(
        Modifier.size(44.dp)
            .semantics {
                role = Role.Button
                contentDescription = "保存入库日期和保质期"
                if (confirming) stateDescription = "已保存"
            }
            .springClickable(shape = CircleShape, haptic = Haptic.Strong, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodIcon(FoodBoxIcons.Check, Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }, tint = tint, size = 22.dp)
    }
}

@Composable
private fun StockDateWheels(value: LocalDate, earliest: LocalDate, today: LocalDate, onChange: ((LocalDate) -> LocalDate) -> Unit) {
    val lastMonth = if (value.year == today.year) today.monthValue else 12
    val lastDay = if (value.year == today.year && value.month == today.month) today.dayOfMonth else value.lengthOfMonth()
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(12.dp))
        NumberWheels(
            WheelColumn("年", value.year, earliest.year..today.year) { year -> onChange { it.withYear(year) } },
            WheelColumn("月", value.monthValue, 1..lastMonth) { month -> onChange { it.withMonth(month) } },
            WheelColumn("日", value.dayOfMonth, 1..lastDay) { day ->
                onChange { it.withDayOfMonth(day.coerceAtMost(it.lengthOfMonth())) }
            },
        )
    }
}

/** 精确数量：单行「数量 … − [数 单位] +」，数字框只给几位数的宽度；可直接改数，失焦时同步回库里的值 */
@Composable
private fun PreciseQuantity(
    vm: PantryViewModel,
    id: Long,
    quantity: Double,
    unit: String,
    depleted: Boolean,
    onStep: (Double) -> Unit,
) {
    val colors = LocalFoodBoxColors.current
    var text by remember(id) { mutableStateOf(trimFloat(quantity)) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(quantity, focused) { if (!focused) text = trimFloat(quantity) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FoodText("数量", TypeLevel.Body, Modifier.weight(1f), color = colors.inkMuted, maxLines = 1)
        IconTap(FoodBoxIcons.Minus, { onStep(-1.0) },
            Modifier.semantics { contentDescription = "减少数量" }, enabled = quantity > 0 && !depleted)
        Spacer(Modifier.width(8.dp))
        NumberBox(
            value = text,
            onChange = { t ->
                text = t
                t.trim().toDoubleOrNull()?.let { vm.setQuantityById(id, it) }
            },
            unit = unit,
            onFocusChange = { focused = it },
        )
        Spacer(Modifier.width(8.dp))
        IconTap(FoodBoxIcons.Plus, { onStep(1.0) },
            Modifier.semantics { contentDescription = "增加数量" }, enabled = !depleted)
    }
}
