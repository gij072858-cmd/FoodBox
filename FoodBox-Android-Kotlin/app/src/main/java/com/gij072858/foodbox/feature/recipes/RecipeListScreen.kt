package com.gij072858.foodbox.feature.recipes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.ActionRow
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.IconTap
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.NavClearance
import com.gij072858.foodbox.core.design.PageGutter
import com.gij072858.foodbox.core.design.PageTop
import com.gij072858.foodbox.core.design.SearchCapsule
import com.gij072858.foodbox.core.design.Segment
import com.gij072858.foodbox.core.design.TextTabs
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.service.matcher.MatchStatus
import com.gij072858.foodbox.core.service.recipe.RecipeSort
import com.gij072858.foodbox.feature.shell.LocalOverlay
import com.gij072858.foodbox.feature.shell.DetailThumbnail
import com.gij072858.foodbox.feature.shell.SharedScopes
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel
import com.gij072858.foodbox.feature.shell.markKey
import com.gij072858.foodbox.feature.shell.nameKey
import com.gij072858.foodbox.feature.shell.sharedName
import com.gij072858.foodbox.feature.shell.sharedThumb
import kotlinx.coroutines.flow.update

private val availOrder = listOf(null, MatchStatus.CanCook, MatchStatus.Almost, MatchStatus.FarAway)

/** Tab 2：菜式列表。筛选与排序全在 ViewModel 后台完成，这里只画结果 */
@Composable
fun RecipeListScreen(scopes: SharedScopes, onOpen: (RecipeRow) -> Unit) {
    val vm = appViewModel { RecipesViewModel(it) }
    ToastEvents(vm.events)
    val state by vm.list.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    val overlay = LocalOverlay.current
    val colors = LocalFoodBoxColors.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val filtered = q.main.isNotEmpty() || q.region.isNotEmpty() || q.type.isNotEmpty() || q.sort != RecipeSort.Default
    val motion = LocalMotionLevel.current
    val selected = if (state.pantryOff) 0 else availOrder.indexOf(q.avail)
    fun rowsFor(tab: Int): List<RecipeRow> =
        availOrder[tab]?.let { state.byAvailability[it].orEmpty() } ?: state.rows

    val openMenu: (RecipeRow) -> Unit = { r ->
        overlay.showSheet {
            FoodText(r.name, TypeLevel.Title, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            ActionRow("加入掌序") {
                overlay.hideSheet()
                vm.addToSchedule(r.id)
            }
            HairlineDivider()
            ActionRow(if (r.favorite) "取消收藏" else "收藏") {
                overlay.hideSheet()
                vm.toggleFavorite(r.id)
            }
        }
    }
    val openFilter: () -> Unit = {
        vm.openDraft()
        overlay.showSheet { RecipeFilterSheet(vm, onDone = overlay::hideSheet) }
    }

    Column(Modifier.fillMaxSize().padding(top = top + PageTop)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = PageGutter),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                FoodText("菜式", TypeLevel.Display, Modifier.padding(start = 4.dp))
                Spacer(Modifier.width(8.dp))
                FoodText("${rowsFor(selected).size} 道", TypeLevel.Meta, Modifier.padding(bottom = 7.dp), color = colors.inkMuted)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchCapsule(q.text, { t -> vm.query.update { it.copy(text = t) } }, "搜索菜名或食材", Modifier.weight(1f))
                Spacer(Modifier.width(2.dp))
                WordToggle("当季", q.seasonOnly) { vm.query.update { it.copy(seasonOnly = !it.seasonOnly) } }
                WordToggle("筛选", filtered, openFilter)
            }
            if (!state.pantryOff) {
                Spacer(Modifier.height(12.dp))
                TextTabs(
                    segments = listOf(
                        Segment("全部"),
                        Segment("能做", "${state.canCook}"),
                        Segment("差一点", "${state.almost}"),
                        Segment("差太多", "${state.farAway}"),
                    ),
                    selected = selected,
                    onSelect = { i -> vm.query.update { it.copy(avail = availOrder[i]) } },
                )
            }
        }
        AnimatedContent(
            targetState = selected,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            transitionSpec = { FoodBoxMotion.tabSlide(motion, targetState > initialState) },
            label = "recipeAvailability",
        ) { tab ->
            val rows = rowsFor(tab)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(PageGutter, 8.dp, PageGutter, bottom + NavClearance),
            ) {
                if (state.loaded && rows.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        Spacer(Modifier.height(24.dp))
                        FoodText("暂无", TypeLevel.Meta, Modifier.padding(start = 4.dp), color = colors.inkMuted)
                    }
                }
                items(rows, key = { it.id }, contentType = { "recipe" }) { r ->
                    RecipeRowView(r, scopes.takeIf { tab == selected }, Modifier.animateItem(),
                        onClick = { onOpen(r) }, onLongClick = { openMenu(r) })
                }
            }
        }
    }
}

/** 文字开关：激活为墨色加粗，未激活浅墨；无底色无图标 */
@Composable
private fun WordToggle(label: String, on: Boolean, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val fg by animateColorAsState(
        if (on) colors.ink else colors.inkFaint,
        spring(dampingRatio = 1f, stiffness = 600f),
        label = "wordToggle",
    )
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .springClickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        FoodText(label, if (on) TypeLevel.Title else TypeLevel.Body, color = fg, maxLines = 1)
    }
}

/**
 * 一行菜式：56dp 照片（无图时为类别字）+ 菜名 + 菜系 · 时长 · 热量。
 * 行尾只在能做时给细勾、差一点时给「差 N」；差太多不标。
 */
@Composable
private fun RecipeRowView(r: RecipeRow, scopes: SharedScopes?, modifier: Modifier = Modifier, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        modifier
            .fillMaxWidth()
            .springClickable(enabled = scopes != null, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(
            r.image,
            (if (scopes == null) Modifier else Modifier.sharedThumb(scopes, markKey(r.id), DetailThumbnail.Recipe))
                .size(DetailThumbnail.Recipe.size),
            corner = DetailThumbnail.Recipe.corner,
            mark = r.tone.mark,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            FoodText(r.name, TypeLevel.Title, if (scopes == null) Modifier else Modifier.sharedName(scopes, nameKey(r.id)), maxLines = 1)
            Spacer(Modifier.height(2.dp))
            FoodText(r.meta, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        }
        if (r.favorite) {
            Spacer(Modifier.width(8.dp))
            FoodIcon(FoodBoxIcons.Star, size = 14.dp, tint = colors.star)
        }
        if (r.badge.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            if (r.canCook) {
                FoodIcon(FoodBoxIcons.Check, size = 16.dp, tint = colors.ink)
            } else {
                FoodText(r.badge, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
            }
        }
    }
}
