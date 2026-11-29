package com.gij072858.foodbox.feature.shell.probe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.ActionRow
import com.gij072858.foodbox.core.design.ChoiceRow
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.SectionTitle
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.ToggleRow
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.Haptic
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.HairlineStyle
import com.gij072858.foodbox.core.design.LiquidGlassSurface
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.feature.shell.PrefActions
import com.gij072858.foodbox.feature.shell.SharedScopes
import com.gij072858.foodbox.feature.shell.sharedThumb

@Immutable
data class ProbeRow(
    val id: Long,
    val name: String,
    val category: String,
    val duration: String,
    val image: String?,
)

/** 页面底部要让出的高度：悬浮胶囊 60 + 上下留白 */
val CapsuleClearance = 108.dp

/**
 * M0 视觉与交互验收台。内容通铺在弥散底色上，只用留白与细线切分；
 * 页内玻璃采样 [LocalAmbientBackdrop]，不能采样自己所在的内容层。
 */
@Composable
fun ProbeScreen(
    rows: List<ProbeRow>,
    prefs: Prefs,
    queueDot: Boolean,
    actions: PrefActions,
    scopes: SharedScopes,
    onQueueDot: (Boolean) -> Unit,
    onSheet: () -> Unit,
    onDialog: () -> Unit,
    onToast: () -> Unit,
    onOpenRecipe: (ProbeRow) -> Unit,
) {
    val colors = LocalFoodBoxColors.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = top + 64.dp, bottom = bottom + CapsuleClearance),
    ) {
        item {
            FoodText("验收台", TypeLevel.Display)
            FoodText("M0", TypeLevel.Meta, color = colors.inkMuted)
        }

        item {
            SectionTitle("字号")
            TypeSample("红烧肉", TypeLevel.Display, "Display 28")
            TypeSample("分区标题", TypeLevel.Title, "Title 18")
            TypeSample("先焯水再煸炒", TypeLevel.Body, "Body 15")
            TypeSample("12:30  250 g  480 kcal", TypeLevel.Meta, "Meta 12")
            TypeSample("灶台 2", TypeLevel.Micro, "Micro 10")
        }

        item {
            SectionTitle("材质")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val ambient = LocalAmbientBackdrop.current
                LiquidGlassSurface(
                    modifier = Modifier
                        .height(48.dp)
                        .springClickable(shape = CircleShape, haptic = Haptic.Strong, onClick = onToast),
                    backdrop = ambient,
                ) {
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        FoodIcon(FoodBoxIcons.Play, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        FoodText("开做", TypeLevel.Body)
                    }
                }
                LiquidGlassSurface(modifier = Modifier.height(48.dp), backdrop = ambient) {
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        FoodIcon(FoodBoxIcons.Clock, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        FoodText("12:30", TypeLevel.Meta)
                    }
                }
                FrostedGlassSurface(
                    modifier = Modifier.size(48.dp),
                    shape = CircleShape,
                    backdrop = ambient,
                    contentAlignment = Alignment.Center,
                ) {
                    FoodIcon(FoodBoxIcons.Search, size = 20.dp)
                }
            }
        }

        item {
            SectionTitle("控件")
            ActionRow("弹层", onSheet)
            HairlineDivider()
            ActionRow("弹窗", onDialog)
            HairlineDivider()
            ActionRow("轻提示", onToast)
            HairlineDivider()
            ToggleRow("关闭仓库", prefs.pantryOff, actions.setPantryOff)
            HairlineDivider()
            ToggleRow("队列圆点", queueDot, onQueueDot)
            HairlineDivider()
            MotionChoice(prefs, actions)
            HairlineDivider()
            ThemeChoice(prefs, actions)
        }

        item {
            SectionTitle("前 30 道")
            if (rows.isEmpty()) FoodText("暂无数据", TypeLevel.Meta, color = colors.inkMuted)
        }

        itemsIndexed(rows, key = { _, r -> r.id }) { i, row ->
            RecipeRowItem(row, scopes) { onOpenRecipe(row) }
            if (i < rows.lastIndex) HairlineDivider()
        }
    }
}

@Composable
private fun TypeSample(sample: String, level: TypeLevel, label: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodText(sample, level, Modifier.weight(1f), maxLines = 1)
        FoodText(label, TypeLevel.Micro, color = LocalFoodBoxColors.current.inkFaint)
    }
}

@Composable
private fun RecipeRowItem(row: ProbeRow, scopes: SharedScopes, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .springClickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(
            image = row.image,
            modifier = Modifier
                .sharedThumb(scopes, thumbKey(row.id))
                .size(48.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            FoodText(row.name, TypeLevel.Title, maxLines = 1)
            if (row.category.isNotEmpty()) FoodText(row.category, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        }
        if (row.duration.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            FoodText(row.duration, TypeLevel.Meta, color = colors.inkMuted)
        }
    }
}

fun thumbKey(id: Long): String = "thumb-$id"

@Composable
fun MotionChoice(prefs: Prefs, actions: PrefActions) {
    ChoiceRow("动效", listOf("完整", "减弱", "关闭"), prefs.motion.ordinal) { actions.setMotion(it) }
}

@Composable
fun ThemeChoice(prefs: Prefs, actions: PrefActions) {
    ChoiceRow("主题", listOf("跟随系统", "浅色", "深色"), prefs.theme.ordinal) { actions.setTheme(it) }
}
