package com.gij072858.foodbox.feature.pantry

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.Haptic
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.SubPage
import com.gij072858.foodbox.core.design.TextTap
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel

/** 盘点：逐行「还有 / 用完」，不弹确认，只发触感 */
@Composable
fun ReconcileScreen(onBack: () -> Unit) {
    val vm = appViewModel { PantryViewModel(it) }
    ToastEvents(vm.events)
    val rows by vm.reconcileRows.collectAsStateWithLifecycle()
    val colors = LocalFoodBoxColors.current
    // 本次已点「还有」的行，淡出以示已核
    var checked by remember { mutableStateOf(setOf<Long>()) }

    SubPage(title = "盘点", subtitle = "${checked.size} / ${rows.size + 0}", onBack = onBack) {
        if (rows.isEmpty()) {
            item(key = "empty") {
                Spacer(Modifier.height(24.dp))
                FoodText("暂无", TypeLevel.Meta, color = colors.inkMuted)
            }
        }
        itemsIndexed(rows, key = { _, r -> r.id }, contentType = { _, _ -> "line" }) { i, r ->
            val done = r.id in checked
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Thumb(r.image, Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    FoodText(r.name, TypeLevel.Body, color = if (done) colors.inkFaint else colors.ink, maxLines = 1)
                    FoodText(r.remaining, TypeLevel.Meta, color = colors.inkFaint, maxLines = 1)
                }
                TextTap("还有", {
                    vm.reconcile(r.id, stillHas = true)
                    checked = checked + r.id
                }, color = if (done) colors.inkFaint else colors.inkMuted)
                TextTap("用完", { vm.reconcile(r.id, stillHas = false) }, haptic = Haptic.Strong)
            }
            if (i < rows.lastIndex) HairlineDivider()
        }
    }
}
