package com.gij072858.foodbox.feature.pantry

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.NumberWheel
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FormGap
import com.gij072858.foodbox.core.design.FormLabel
import com.gij072858.foodbox.core.design.InnerShape
import com.gij072858.foodbox.core.design.InputBox
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.PickBox
import com.gij072858.foodbox.core.design.SlideSegment
import com.gij072858.foodbox.core.design.SolidButton
import com.gij072858.foodbox.core.design.StepperBox
import com.gij072858.foodbox.core.design.TextTap
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.fieldFill
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.StorageLocation

/** 保质期可选天数；0 为不设 */
private val shelfSteps = listOf(0, 1, 2, 3, 5, 7, 10, 14, 30, 60, 90, 180, 365)
private val levelOptions = listOf(GranularLevel.Plenty, GranularLevel.Some, GranularLevel.Low)

/**
 * 自己填一样食材。从上到下：名称（目录里有同名的直接给出，点一下就从目录加）→ 分类（点开就地选）
 * → 存放 → 有多少（档位 / 精确）→ 保质期（步进）→ 入库。只有名称必填。
 */
@Composable
fun ColumnScope.CustomItemSheet(vm: PantryViewModel, onDone: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var location by remember { mutableIntStateOf(0) }
    var exact by remember { mutableIntStateOf(0) }
    var level by remember { mutableIntStateOf(0) }
    var qty by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var shelf by remember { mutableIntStateOf(0) }
    val matches = remember(name) { vm.catalogMatches(name) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FoodText("自己填", TypeLevel.Title, Modifier.weight(1f))
        FoodText("只有名称必填", TypeLevel.Meta, color = colors.inkFaint)
    }
    Spacer(Modifier.height(16.dp))

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .imePadding(),
    ) {
        FormLabel("名称")
        InputBox(name, { name = it }, "比如 腊肠", Modifier.fillMaxWidth())
        AnimatedVisibility(matches.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(10.dp))
                FoodText("目录里有，点一下直接加", TypeLevel.Meta, color = colors.inkMuted)
                matches.forEach { m ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .springClickable {
                                vm.addFromCatalog(m)
                                onDone()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(vm.imageOf(m), Modifier.size(36.dp), corner = 10.dp, mark = m.take(1))
                        Spacer(Modifier.width(12.dp))
                        FoodText(m, TypeLevel.Body, Modifier.weight(1f), maxLines = 1)
                        FoodIcon(FoodBoxIcons.Plus, size = 18.dp, tint = colors.ink)
                    }
                }
            }
        }

        FormGap()
        FormLabel("分类", hint = "选填")
        PickBox(category, "未分类", { picking = !picking }, Modifier.fillMaxWidth())
        AnimatedVisibility(picking, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            CategoryPanel(
                options = vm.catalogCategories,
                current = category,
                onPick = { category = it; picking = false },
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        FormGap()
        FormLabel("放在哪")
        SlideSegment(listOf("冷藏", "冷冻", "常温"), location, { location = it }, compact = true)

        FormGap()
        FormLabel("有多少")
        SlideSegment(listOf("大概", "精确数量"), exact, { exact = it }, compact = true)
        Spacer(Modifier.height(10.dp))
        AnimatedContent(
            targetState = exact == 1,
            transitionSpec = { fadeIn() togetherWith fadeOut() using SizeTransform(clip = false) },
            label = "customQty",
        ) { precise ->
            if (precise) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InputBox(qty, { qty = it }, "数量", Modifier.weight(1f), numeric = true)
                    InputBox(unit, { unit = it }, "单位 如 根", Modifier.weight(1f))
                }
            } else {
                SlideSegment(listOf("充足", "还有一些", "快没了"), level, { level = it }, compact = true)
            }
        }

        FormGap()
        NumberWheel("保质期 · 选填", shelf, shelfSteps, { shelf = it }, Modifier.fillMaxWidth(),
            format = { if (it == 0) "不设" else "$it 天" })
        Spacer(Modifier.height(24.dp))
    }

    SolidButton(
        if (name.isBlank()) "先填名称" else "入库",
        enabled = name.isNotBlank(),
        onClick = {
            vm.addCustom(
                name = name,
                category = category,
                quantity = if (exact == 1) qty.trim().toDoubleOrNull() else null,
                unit = if (exact == 1) unit else "",
                shelfDays = shelf.takeIf { it > 0 },
                location = StorageLocation.entries[location],
                level = levelOptions[level],
            )
            onDone()
        },
    )
}

/**
 * 分类面板：显式的「未分类」+ 目录分类，顶部可直接新建一个分类。
 * 点已选项不再悄悄清空，只是保持并收起。
 */
@Composable
private fun CategoryPanel(options: List<String>, current: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalFoodBoxColors.current
    var custom by remember { mutableStateOf("") }
    Column(
        modifier
            .fillMaxWidth()
            .clip(InnerShape)
            .background(fieldFill())
            .heightIn(max = 280.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InputBox(custom, { custom = it }, "新分类", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TextTap(
                "用这个",
                { val t = custom.trim(); if (t.isNotEmpty()) onPick(t) },
                enabled = custom.isNotBlank(),
                color = if (custom.isNotBlank()) colors.ink else colors.inkFaint,
            )
        }
        Spacer(Modifier.height(4.dp))
        CategoryRow("未分类", current.isEmpty()) { onPick("") }
        options.forEach { c -> CategoryRow(c, c == current) { onPick(c) } }
    }
}

@Composable
private fun CategoryRow(label: String, on: Boolean, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier.fillMaxWidth().height(44.dp).springClickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodText(label, TypeLevel.Body, Modifier.weight(1f), color = if (on) colors.ink else colors.inkMuted, maxLines = 1)
        if (on) FoodIcon(FoodBoxIcons.Check, size = 16.dp, tint = colors.ink)
    }
}
