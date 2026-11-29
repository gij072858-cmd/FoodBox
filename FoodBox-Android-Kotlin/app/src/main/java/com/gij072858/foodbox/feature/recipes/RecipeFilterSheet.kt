package com.gij072858.foodbox.feature.recipes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.gij072858.foodbox.core.design.DishTone
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.SolidButton
import com.gij072858.foodbox.core.design.TextTabs
import com.gij072858.foodbox.core.design.TextTap
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.service.recipe.RecipeQuery
import com.gij072858.foodbox.core.service.recipe.RecipeSort
import kotlinx.coroutines.flow.update

/**
 * 筛选浮窗：草稿态，改动先存草稿，点「查看 N 道」才写回列表。
 * 排序为文字分段；主料为 3 列照片格（未选压暗，选中全亮 + 墨色细描边）；
 * 菜系 / 类型为纯文字流，选中只靠墨色加粗表达，没有底色与胶囊。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.RecipeFilterSheet(vm: RecipesViewModel, onDone: () -> Unit) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val count by vm.draftCount.collectAsStateWithLifecycle()
    val facets by vm.facets.collectAsStateWithLifecycle()
    val colors = LocalFoodBoxColors.current
    val d = draft ?: return
    val set: ((RecipeQuery) -> RecipeQuery) -> Unit = { f -> vm.draft.update { it?.let(f) } }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FoodText("筛选", TypeLevel.Title, Modifier.weight(1f))
        FoodText("$count 道", TypeLevel.Meta, color = colors.inkMuted)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 480.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        GroupLabel("排序")
        TextTabs(
            options = RecipeSort.entries.map { it.label },
            selected = d.sort.ordinal,
            onSelect = { i -> set { it.copy(sort = RecipeSort.entries[i]) } },
            compact = true,
        )

        GroupLabel("主料")
        MainGrid(facets.mains, facets.mainImages, d.main) { v -> set { it.copy(main = if (it.main == v) "" else v) } }

        GroupLabel("菜系")
        WordFlow(facets.regions, d.region) { v -> set { it.copy(region = if (it.region == v) "" else v) } }

        GroupLabel("类型")
        WordFlow(facets.types, d.type) { v -> set { it.copy(type = if (it.type == v) "" else v) } }
        Spacer(Modifier.height(8.dp))
    }

    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // 清除即生效并关闭，不必再点「查看」
        TextTap("清除", {
            set { it.copy(main = "", region = "", type = "", sort = RecipeSort.Default) }
            vm.commitDraft()
            onDone()
        }, color = colors.inkMuted)
        Spacer(Modifier.width(12.dp))
        SolidButton(
            "查看 $count 道",
            onClick = {
                vm.commitDraft()
                onDone()
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun GroupLabel(text: String) {
    Spacer(Modifier.height(20.dp))
    FoodText(text, TypeLevel.Meta, color = LocalFoodBoxColors.current.inkFaint)
    Spacer(Modifier.height(4.dp))
}

/** 纯文字流：未选浅墨常规字重，选中墨色加粗；44dp 触控高度，无底色 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordFlow(options: List<String>, selected: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { v -> Word(v, on = v == selected) { onPick(v) } }
    }
}

@Composable
private fun Word(label: String, on: Boolean, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val fg by animateColorAsState(
        if (on) colors.ink else colors.inkMuted,
        spring(dampingRatio = 1f, stiffness = 600f),
        label = "wordFg",
    )
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .springClickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        FoodText(label, if (on) TypeLevel.Title else TypeLevel.Body, color = fg, maxLines = 1)
    }
}

/** 主料：3 列照片格 */
@Composable
private fun MainGrid(mains: List<String>, images: Map<String, String>, selected: String, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        mains.chunked(3).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { v ->
                    MainTile(v, images[v], on = v == selected, dimmed = selected.isNotEmpty() && v != selected, Modifier.weight(1f)) {
                        onPick(v)
                    }
                }
                repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 一格主料：有选中项时其余格压暗；选中格 1dp 墨色描边，无勾选徽标 */
@Composable
private fun MainTile(label: String, image: String?, on: Boolean, dimmed: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val shape = RoundedCornerShape(14.dp)
    val edge by animateColorAsState(
        if (on) colors.ink else colors.ink.copy(alpha = 0f),
        spring(dampingRatio = 1f, stiffness = 600f),
        label = "tileEdge",
    )
    val fade by animateFloatAsState(
        if (dimmed) 0.45f else 1f,
        spring(dampingRatio = 1f, stiffness = 500f),
        label = "tileFade",
    )
    Box(
        modifier
            .aspectRatio(1.25f)
            .graphicsLayer { alpha = fade }
            .clip(shape)
            .background(colors.hairline)
            .border(1.dp, edge, shape)
            .springClickable(shape = shape, onClick = onClick),
    ) {
        if (image != null) {
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))),
            )
        } else {
            FoodText(DishTone.of(label).mark, TypeLevel.Title, Modifier.align(Alignment.Center), color = colors.inkFaint)
        }
        FoodText(
            label,
            TypeLevel.Meta,
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 8.dp),
            color = if (image != null) Color.White else colors.ink,
            maxLines = 1,
        )
    }
}
