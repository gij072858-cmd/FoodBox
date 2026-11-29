package com.gij072858.foodbox.feature.recipes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.NumberWheels
import com.gij072858.foodbox.core.design.WheelColumn
import com.gij072858.foodbox.core.design.AddRow
import com.gij072858.foodbox.core.design.BottomFloat
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FormGap
import com.gij072858.foodbox.core.design.FormLabel
import com.gij072858.foodbox.core.design.GlassButton
import com.gij072858.foodbox.core.design.IconTap
import com.gij072858.foodbox.core.design.InputBox
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.OptionSheet
import com.gij072858.foodbox.core.design.PickBox
import com.gij072858.foodbox.core.design.SectionTitle
import com.gij072858.foodbox.core.design.SlideSegment
import com.gij072858.foodbox.core.design.SolidButton
import com.gij072858.foodbox.core.design.StepperBox
import com.gij072858.foodbox.core.design.SubPage
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.fieldFill
import com.gij072858.foodbox.core.design.MultiSegment
import com.gij072858.foodbox.core.design.TextTap
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.feature.shell.LocalOverlay
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 新建 / 编辑菜式：单列表单，四组（基础 / 时令 / 食材 / 步骤）。
 * 三种控件各司其职：输入框打字，带下箭头的框点开浮窗选，滑块分段几选一。
 * 时令点开 12 个月的日历浮窗多选；底部玻璃「保存」。
 */
@Composable
fun RecipeEditorScreen(id: Long, onBack: () -> Unit, onSaved: (Long, String) -> Unit) {
    val vm = appViewModel(key = "edit-$id") { RecipeEditorViewModel(it, id) }
    val lists = appViewModel { RecipesViewModel(it) }
    val facets by lists.facets.collectAsStateWithLifecycle()
    ToastEvents(vm.events)
    LaunchedEffect(vm) { vm.saved.collect { onSaved(it, vm.name.trim()) } }
    val colors = LocalFoodBoxColors.current
    val overlay = LocalOverlay.current

    /** 单选浮窗：可从已有值里挑，也可自填 */
    fun pick(title: String, options: List<String>, current: String, custom: String, set: (String) -> Unit) {
        overlay.showSheet {
            OptionSheet(
                title = title,
                options = options,
                selected = setOf(current),
                multi = false,
                onToggle = { v -> set(if (v == current) "" else v) },
                onDone = overlay::hideSheet,
                customPlaceholder = custom,
            )
        }
    }

    SubPage(
        title = if (vm.editing) "编辑菜式" else "新建菜式",
        subtitle = "只有菜名和至少一步步骤必填",
        onBack = onBack,
        bottomExtra = 104.dp,
        overlay = {
            BottomFloat {
                GlassButton(
                    label = if (vm.name.isBlank()) "先填菜名" else "保存",
                    icon = FoodBoxIcons.Check,
                    enabled = vm.name.isNotBlank(),
                    onClick = vm::save,
                )
            }
        },
    ) {
        if (!vm.loaded) {
            item(key = "loading") { FoodText("读取中", TypeLevel.Meta, color = colors.inkMuted) }
            return@SubPage
        }

        item(key = "base", contentType = "group") {
            SectionTitle("基础")
            Spacer(Modifier.height(8.dp))
            FormLabel("菜名")
            InputBox(vm.name, { vm.name = it }, "比如 番茄炒蛋", Modifier.fillMaxWidth(), level = TypeLevel.Title)

            FormGap()
            FormLabel("主料", hint = "用于筛选和配图")
            PickBox(vm.mainCategory, "选一个", {
                pick("主料", facets.mains, vm.mainCategory, "没有合适的？自己填") { vm.mainCategory = it }
            }, Modifier.fillMaxWidth())

            FormGap()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    FormLabel("菜系", hint = "选填")
                    PickBox(vm.region, "不限", {
                        pick("菜系", facets.regions, vm.region, "自己填") { vm.region = it }
                    }, Modifier.fillMaxWidth())
                }
                Column(Modifier.weight(1f)) {
                    FormLabel("类型", hint = "选填")
                    PickBox(vm.cuisine, "不限", {
                        pick("类型", facets.types, vm.cuisine, "自己填") { vm.cuisine = it }
                    }, Modifier.fillMaxWidth())
                }
            }

            FormGap()
            val minutes = vm.duration.trim().toIntOrNull() ?: 0
            NumberWheels(
                WheelColumn("用时", minutes, (0..240 step 5).toList(),
                    format = { if (it == 0) "不设" else "$it 分钟" }) { vm.duration = if (it == 0) "" else it.toString() },
                WheelColumn("份数", vm.servings, 1..maxOf(30, vm.servings), format = { "$it 人份" }) { vm.servings = it },
            )

            FormGap()
            FormLabel("难度")
            SlideSegment(listOf("简单", "中等", "困难"), vm.difficulty, { vm.difficulty = it }, compact = true)

            FormGap()
            FormLabel("简介", hint = "选填")
            InputBox(vm.intro, { vm.intro = it }, "一两句话说说这道菜", Modifier.fillMaxWidth(), singleLine = false)
        }

        item(key = "season", contentType = "group") {
            SectionTitle("时令")
            Spacer(Modifier.height(8.dp))
            FormLabel("当季月份", hint = "选填 · 可多选")
            PickBox(monthsLabel(vm.months), "不限季节", {
                overlay.showSheet { MonthSheet(vm, onDone = overlay::hideSheet) }
            }, Modifier.fillMaxWidth())
        }

        item(key = "ing-title", contentType = "title") {
            SectionTitle("食材") {
                FoodText("${vm.ingredients.count { it.name.isNotBlank() }} 样", TypeLevel.Meta, color = colors.inkFaint)
            }
            Spacer(Modifier.height(4.dp))
        }
        itemsIndexed(vm.ingredients, key = { _, d -> System.identityHashCode(d) }, contentType = { _, _ -> "ing" }) { i, d ->
            IngredientEditor(i + 1, d, vm, onRemove = { vm.ingredients.remove(d) })
        }
        item(key = "ing-add", contentType = "add") {
            AddRow("添加食材", { vm.ingredients += IngredientDraft() })
        }

        item(key = "step-title", contentType = "title") {
            SectionTitle("步骤") {
                FoodText("${vm.steps.count { it.text.isNotBlank() }} 步", TypeLevel.Meta, color = colors.inkFaint)
            }
            Spacer(Modifier.height(4.dp))
        }
        itemsIndexed(vm.steps, key = { _, d -> System.identityHashCode(d) }, contentType = { _, _ -> "step" }) { i, d ->
            StepEditor(i + 1, d, canRemove = vm.steps.size > 1, onRemove = { vm.steps.remove(d) })
        }
        item(key = "step-add", contentType = "add") {
            AddRow("添加一步", { vm.steps += StepDraft() })
        }
    }
}

/** 月份集合的短文案：连续段合并，如「3–5 月、9 月」 */
private fun monthsLabel(months: Set<Int>): String {
    if (months.isEmpty()) return ""
    if (months.size == 12) return "全年"
    val sorted = months.sorted()
    val parts = mutableListOf<String>()
    var start = sorted.first()
    var prev = start
    for (m in sorted.drop(1) + listOf(-1)) {
        if (m == prev + 1) {
            prev = m
            continue
        }
        parts += if (start == prev) "$start 月" else "$start–$prev 月"
        start = m
        prev = m
    }
    return parts.joinToString("、")
}

/** 时令浮窗：4×3 月份格，点一下选中 / 取消；上方快捷按季节一键选 */
@Composable
private fun ColumnScope.MonthSheet(vm: RecipeEditorViewModel, onDone: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FoodText("当季月份", TypeLevel.Title, Modifier.weight(1f))
        FoodText(if (vm.months.isEmpty()) "可多选" else "已选 ${vm.months.size} 个月", TypeLevel.Meta, color = colors.inkFaint)
    }
    Spacer(Modifier.height(12.dp))
    val seasons = linkedMapOf("春" to setOf(3, 4, 5), "夏" to setOf(6, 7, 8),
        "秋" to setOf(9, 10, 11), "冬" to setOf(12, 1, 2))
    val selected = seasons.filterValues { vm.months.containsAll(it) }.keys
    MultiSegment(seasons.keys.toList(), selected) { label ->
        val season = seasons.getValue(label)
        vm.months = if (label in selected) vm.months - season else vm.months + season
    }
    TextTap("清空", { vm.months = emptySet() }, enabled = vm.months.isNotEmpty())
    Spacer(Modifier.height(14.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (1..12).chunked(4).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { m -> MonthCell(m, m in vm.months, Modifier.weight(1f)) {
                    vm.months = if (m in vm.months) vm.months - m else vm.months + m
                } }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    SolidButton("完成", onDone)
}

/** 一格月份：未选淡墨底，选中墨色实底反白字 */
@Composable
private fun MonthCell(month: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(if (on) colors.indicator else fieldFill(), spring(dampingRatio = 1f, stiffness = 600f), label = "monthBg")
    val fg by animateColorAsState(if (on) colors.onIndicator else colors.ink, spring(dampingRatio = 1f, stiffness = 600f), label = "monthFg")
    Box(
        modifier
            .aspectRatio(1.35f)
            .clip(shape)
            .background(bg)
            .springClickable(shape = shape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            FoodText("$month", TypeLevel.Title, color = fg)
            FoodText("月", TypeLevel.Meta, Modifier.padding(start = 2.dp, bottom = 2.dp), color = fg)
        }
    }
}

/** 勾选框 + 文字：多选开关，和单选滑块区分开 */
@Composable
private fun CheckLabel(label: String, checked: Boolean, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val shape = RoundedCornerShape(6.dp)
    Row(
        Modifier
            .heightIn(min = 40.dp)
            .springClickable(onClick = onClick)
            .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(shape)
                .background(if (checked) colors.indicator else fieldFill())
                .border(1.dp, if (checked) colors.indicator else colors.inkFaint, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) FoodIcon(FoodBoxIcons.Check, size = 14.dp, tint = colors.onIndicator)
        }
        Spacer(Modifier.width(8.dp))
        FoodText(label, TypeLevel.Body, color = colors.ink, maxLines = 1)
    }
}

/** 一样食材：名称（目录联想）· 用量 + 单位 · 可选 / 调料 勾选 */
@Composable
private fun IngredientEditor(index: Int, d: IngredientDraft, vm: RecipeEditorViewModel, onRemove: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    var focused by remember { mutableStateOf(false) }
    val suggestions by produceState(emptyList<String>(), d.name, focused) {
        value = if (!focused) emptyList() else withContext(Dispatchers.Default) { vm.suggest(d.name) }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoodText("食材 $index", TypeLevel.Meta, Modifier.weight(1f), color = colors.inkMuted)
            IconTap(FoodBoxIcons.Trash, onRemove, tint = colors.inkFaint, size = 18.dp)
        }
        InputBox(d.name, { d.name = it }, "名称，如 鸡蛋", Modifier.fillMaxWidth(), onFocusChange = { focused = it })
        if (suggestions.isNotEmpty()) {
            Row(
                Modifier
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                suggestions.forEach { s -> TextTap(s, { d.name = s }) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InputBox(d.amount, { d.amount = it }, "用量", Modifier.weight(1f), numeric = true)
            InputBox(d.unit, { d.unit = it }, "单位 如 个", Modifier.weight(1f))
        }
        Row(Modifier.padding(top = 4.dp)) {
            CheckLabel("可选", !d.required) { d.required = !d.required }
            CheckLabel("调料", d.seasoning) { d.seasoning = !d.seasoning }
        }
    }
}

/** 一步：序号 + 多行正文 + 用时（选填） */
@Composable
private fun StepEditor(index: Int, d: StepDraft, canRemove: Boolean, onRemove: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoodText("第 $index 步", TypeLevel.Meta, Modifier.weight(1f), color = colors.inkMuted)
            if (canRemove) IconTap(FoodBoxIcons.Trash, onRemove, tint = colors.inkFaint, size = 18.dp)
        }
        InputBox(d.text, { d.text = it }, "这一步做什么", Modifier.fillMaxWidth(), singleLine = false)
        Spacer(Modifier.height(8.dp))
        InputBox(d.minutes, { d.minutes = it }, "用时（选填）", Modifier.width(160.dp), numeric = true, suffix = "分钟")
    }
}
