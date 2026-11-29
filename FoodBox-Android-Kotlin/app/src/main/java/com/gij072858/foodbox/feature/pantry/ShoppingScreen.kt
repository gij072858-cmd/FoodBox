package com.gij072858.foodbox.feature.pantry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.service.pantry.ShoppingSource
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel

@Composable
fun ShoppingScreen(onBack: () -> Unit) {
    val vm = appViewModel { PantryViewModel(it) }
    ToastEvents(vm.events)
    val rows by vm.shopping.collectAsStateWithLifecycle()
    val checked by vm.checked.collectAsStateWithLifecycle()
    val colors = LocalFoodBoxColors.current
    var draft by rememberSaveable { mutableStateOf("") }
    val checkedKeys = remember(checked) { checked.mapTo(hashSetOf()) { it.row.key } }

    // 离开页面时，把勾过的统一入库
    DisposableEffect(Unit) { onDispose { vm.commitChecked() } }

    // 勾上的行留在原分组里，等离开再消失
    val display = remember(rows, checked) {
        val present = rows.mapTo(hashSetOf()) { it.row.key }
        rows + checked.filterNot { it.row.key in present }
    }

    SubPage(title = "待买清单", onBack = onBack) {
        item(key = "add") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                LineField(draft, { draft = it }, "手动添加", Modifier.weight(1f))
                IconTap(FoodBoxIcons.Plus, {
                    if (draft.isNotBlank()) {
                        vm.addExtra(draft)
                        draft = ""
                    }
                }, Modifier.semantics { contentDescription = "加入待买清单" }, enabled = draft.isNotBlank())
            }
        }
        if (display.isEmpty()) {
            item(key = "empty") {
                FoodText("清单是空的", TypeLevel.Body, Modifier.padding(top = 20.dp), color = colors.inkMuted)
            }
        }
        display.groupBy { it.row.meal }.entries.forEachIndexed { index, (meal, group) ->
            item(key = "title:$meal") {
                if (index > 0) HairlineDivider(Modifier.padding(top = 8.dp))
                Column(Modifier.padding(start = 4.dp)) {
                    SectionTitle(if (meal == null) "日常补货" else ScheduleMeals.title(meal))
                }
            }
            items(group, key = { it.row.key }) { entry ->
                val on = entry.row.key in checkedKeys
                if (entry.row.source == ShoppingSource.Manual) {
                    SwipeRow("删除", { vm.dropExtra(entry.row.line.name) }) {
                        ShoppingRowView(entry, on) { vm.toggleChecked(entry) }
                    }
                } else {
                    ShoppingRowView(entry, on) { vm.toggleChecked(entry) }
                }
            }
        }
        if (checked.isNotEmpty()) {
            item(key = "hint") {
                FoodText("勾选的离开时入库", TypeLevel.Meta, Modifier.padding(top = 20.dp, bottom = 8.dp), color = colors.inkFaint)
            }
        }
    }
}

/** 待买一行：名称 / 数量·来源 + 行尾圆圈；勾上后整行变淡，再点一次撤销 */
@Composable
private fun ShoppingRowView(entry: ShoppingItemRow, checked: Boolean, onToggle: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 只让文字变淡，勾选圆圈保持墨色，勾上后一眼可见
        Column(Modifier.weight(1f).padding(start = 4.dp).graphicsLayer { alpha = if (checked) 0.45f else 1f }) {
            FoodText(entry.row.line.name, TypeLevel.Body)
            val subtitle = listOf(entry.amount, entry.label).filter { it.isNotBlank() }.joinToString(" · ")
            if (subtitle.isNotEmpty()) FoodText(subtitle, TypeLevel.Meta, color = colors.inkMuted)
        }
        CheckCircle(checked, onToggle)
    }
}
