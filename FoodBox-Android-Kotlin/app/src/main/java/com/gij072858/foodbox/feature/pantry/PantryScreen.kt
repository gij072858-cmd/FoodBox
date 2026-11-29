package com.gij072858.foodbox.feature.pantry

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodBoxColors
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.IconTap
import com.gij072858.foodbox.core.design.LiquidGlassSurface
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.NavClearance
import com.gij072858.foodbox.core.design.PageGutter
import com.gij072858.foodbox.core.design.PageTop
import com.gij072858.foodbox.core.design.PhotoCard
import com.gij072858.foodbox.core.design.SearchCapsule
import com.gij072858.foodbox.core.design.TextTabs
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.service.pantry.PantryFilter
import com.gij072858.foodbox.feature.shell.LocalOverlay
import com.gij072858.foodbox.feature.shell.DetailThumbnail
import com.gij072858.foodbox.feature.shell.PantryItemRoute
import com.gij072858.foodbox.feature.shell.SharedScopes
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel
import com.gij072858.foodbox.feature.shell.sharedName
import com.gij072858.foodbox.feature.shell.sharedThumb

/** 仓库的二级页 */
enum class PantryDest { Catalog, Starter, Shopping }

/** Tab 1：仓库主页。内容通铺在弥散底色上，只用留白与细线切分 */
@Composable
fun PantryScreen(
    scopes: SharedScopes,
    onOpenItem: (PantryItemRoute) -> Unit,
    onOpen: (PantryDest) -> Unit,
    onCook: () -> Unit,
) {
    val vm = appViewModel { PantryViewModel(it) }
    ToastEvents(vm.events)
    val header by vm.header.collectAsStateWithLifecycle()
    val rowsByFilter by vm.rowsByFilter.collectAsStateWithLifecycle()
    val requestedFilter by vm.filter.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val covers by vm.emptyCovers.collectAsStateWithLifecycle()
    val overlay = LocalOverlay.current
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val filters = PantryFilter.entries.filter {
        when (it) {
            PantryFilter.Expiring -> header.expiring > 0
            PantryFilter.Expired -> header.expired > 0
            else -> true
        }
    }
    val filter = requestedFilter.takeIf { it in filters } ?: PantryFilter.All
    LaunchedEffect(requestedFilter, filters, rowsByFilter.isNotEmpty()) {
        if (rowsByFilter.isNotEmpty() && requestedFilter !in filters) vm.filter.value = PantryFilter.All
    }

    val openDetail: (ItemRow) -> Unit = { row ->
        onOpenItem(PantryItemRoute(row.id, row.name, row.image.orEmpty()))
    }
    val adjustStock: (Long) -> Unit = { id ->
        overlay.showSheet { ItemQuantitySheet(vm, id, onClose = overlay::hideSheet) }
    }
    val openMenu: () -> Unit = {
        overlay.showSheet {
            PantryMenu(
                onPick = { dest ->
                    overlay.hideSheet()
                    onOpen(dest)
                },
                onCustom = { overlay.showSheet { CustomItemSheet(vm, onDone = overlay::hideSheet) } },
            )
        }
    }

    Column(Modifier.fillMaxSize().padding(top = top + PageTop)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter)) {
            FoodText(header.greeting, TypeLevel.Display, maxLines = 2)
            FoodText(
                buildString {
                    append("在库 ${header.inStock}")
                    if (header.expiring > 0) append(" · 临期 ${header.expiring}")
                    if (header.expired > 0) append(" · 已过期 ${header.expired}")
                },
                TypeLevel.Meta,
                modifier = Modifier.padding(start = 5.dp, top = 1.dp),
                color = colors.inkMuted,
            )
            if (header.expiringRows.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                ExpiringStrip(header.expiringRows, openDetail, onCook)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchCapsule(query, { vm.query.value = it }, "搜索食材", Modifier.weight(1f))
                Spacer(Modifier.width(4.dp))
                IconTap(FoodBoxIcons.Plus, openMenu)
            }
            Spacer(Modifier.height(12.dp))
            TextTabs(
                options = filters.map { it.label },
                selected = filters.indexOf(filter),
                onSelect = { vm.filter.value = filters[it] },
            )
        }
        AnimatedContent(
            targetState = filter,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            transitionSpec = { FoodBoxMotion.tabSlide(motion, targetState.ordinal > initialState.ordinal) },
            label = "pantryFilter",
        ) { tab ->
            val rows = rowsByFilter[tab].orEmpty()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(PageGutter, 4.dp, PageGutter, bottom + NavClearance),
            ) {
                if (rowsByFilter.isNotEmpty() && rows.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        Spacer(Modifier.height(20.dp))
                        if (header.inStock == 0 && tab == PantryFilter.All && query.isEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PhotoCard(
                                    images = covers.starter,
                                    title = "新手包",
                                    caption = if (covers.starterCount > 0) "${covers.starterCount} 套模板" else "",
                                    onClick = { onOpen(PantryDest.Starter) },
                                    modifier = Modifier.weight(1f),
                                )
                                PhotoCard(
                                    images = covers.catalog,
                                    title = "目录",
                                    caption = if (covers.catalogCount > 0) "${covers.catalogCount} 样" else "",
                                    onClick = { onOpen(PantryDest.Catalog) },
                                    modifier = Modifier.weight(1f),
                                    reverse = true,
                                )
                            }
                        } else {
                            FoodText("暂无", TypeLevel.Meta, color = colors.inkMuted)
                        }
                    }
                }
                itemsIndexed(rows, key = { _, r -> r.id }, contentType = { _, _ -> "item" }) { i, r ->
                    SwipeRow(
                        actionLabel = if (r.depleted) "恢复" else "用完",
                        onAction = { if (tab == filter) vm.setDepleted(r.id, !r.depleted) },
                    ) {
                        ItemRowView(
                            r = r,
                            scopes = scopes.takeIf { tab == filter && motion == MotionLevel.Full },
                            enabled = tab == filter,
                            onOpen = { openDetail(r) },
                            onAdjust = { adjustStock(r.id) },
                        )
                    }
                    if (i < rows.lastIndex) HairlineDivider()
                }
            }
        }
    }
}

/** 行内容打开详情，行尾库存操作拥有独立的触控区。 */
@Composable
private fun ItemRowView(r: ItemRow, scopes: SharedScopes?, enabled: Boolean, onOpen: () -> Unit, onAdjust: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .springClickable(enabled = enabled, onClick = onOpen)
                .graphicsLayer { alpha = if (r.depleted) 0.45f else 1f }
                .padding(top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val imageModifier = if (scopes == null || r.image == null) Modifier
                else Modifier.sharedThumb(scopes, pantryImageKey(r.id), DetailThumbnail.Pantry)
            Thumb(r.image, imageModifier.size(DetailThumbnail.Pantry.size), corner = DetailThumbnail.Pantry.corner)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                val sharedName = if (scopes == null) Modifier else Modifier.sharedName(scopes, pantryNameKey(r.id))
                FoodText(r.name, TypeLevel.Title, sharedName, maxLines = 1)
                val meta = if (r.level == null) listOf(r.remaining, r.expiry).filter(String::isNotBlank).joinToString(" · ")
                    else r.expiry
                if (meta.isNotEmpty()) FoodText(meta, TypeLevel.Meta, color = colors.pantryExpiryColor(r.expiryFilter), maxLines = 1)
            }
        }
        val statusColor = when (r.level) {
            GranularLevel.Low -> colors.danger
            GranularLevel.Some, GranularLevel.Unset -> colors.near
            GranularLevel.Plenty -> colors.ok
            null -> null
        }
        if (statusColor != null) {
            LiquidGlassSurface(
                modifier = Modifier.size(16.dp).semantics { contentDescription = r.remaining },
                backdrop = LocalAmbientBackdrop.current,
                tint = statusColor.copy(alpha = if (colors.isDark) 0.70f else 0.58f),
                effectScale = 0.25f,
                shadow = false,
            ) {}
            Spacer(Modifier.width(6.dp))
        }
        IconTap(
            FoodBoxIcons.SlidersHorizontal,
            onAdjust,
            Modifier.semantics { role = Role.Button; contentDescription = "调整${r.name}库存" },
            tint = colors.inkMuted,
            enabled = enabled,
        )
    }
}

/** 临期高亮条：单行轻毛玻璃，最多 3 个名字 + 去配一餐 */
@Composable
private fun ExpiringStrip(rows: List<ItemRow>, onOpen: (ItemRow) -> Unit, onCook: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    FrostedGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = CircleShape,
        backdrop = LocalAmbientBackdrop.current,
        shadow = false,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoodIcon(FoodBoxIcons.Clock, size = 18.dp, tint = colors.near)
            Spacer(Modifier.width(6.dp))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                rows.forEachIndexed { i, r ->
                    if (i > 0) FoodText("·", TypeLevel.Meta, Modifier.padding(horizontal = 4.dp), color = colors.inkFaint)
                    Box(
                        Modifier.weight(1f, fill = false).heightIn(min = 44.dp)
                            .springClickable { onOpen(r) },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        FoodText(r.name, TypeLevel.Title, maxLines = 1)
                    }
                }
            }
            IconTap(FoodBoxIcons.Sichu, onCook,
                Modifier.semantics { role = Role.Button; contentDescription = "去配一餐" }, size = 22.dp)
        }
    }
}

internal fun FoodBoxColors.pantryExpiryColor(filter: PantryFilter?) = when (filter) {
    PantryFilter.Expiring -> near
    PantryFilter.Expired -> danger
    else -> inkMuted
}

/** 右侧 + 菜单：图标 + 名称 + 一句用途，四个入口 */
@Composable
private fun PantryMenu(onPick: (PantryDest) -> Unit, onCustom: () -> Unit) {
    FoodText("添加食材", TypeLevel.Title)
    Spacer(Modifier.height(8.dp))
    MenuRow(FoodBoxIcons.Search, "从目录挑", "1000 样常见食材") { onPick(PantryDest.Catalog) }
    HairlineDivider()
    MenuRow(FoodBoxIcons.Edit, "自己填", "目录里没有的") { onCustom() }
    HairlineDivider()
    MenuRow(FoodBoxIcons.Layers, "新手包", "按地域一次备齐") { onPick(PantryDest.Starter) }
    HairlineDivider()
    MenuRow(FoodBoxIcons.Cart, "购物清单", "用完的和缺的") { onPick(PantryDest.Shopping) }
}

@Composable
private fun MenuRow(icon: Int, title: String, note: String, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .springClickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodIcon(icon, size = 22.dp, tint = colors.ink)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            FoodText(title, TypeLevel.Title, maxLines = 1)
            FoodText(note, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        }
        FoodIcon(FoodBoxIcons.Chevron, size = 18.dp, tint = colors.inkFaint)
    }
}
