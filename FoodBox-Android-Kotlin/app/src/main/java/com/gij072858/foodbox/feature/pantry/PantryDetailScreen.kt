package com.gij072858.foodbox.feature.pantry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.DetailHero
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.GlassSection
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.PageGutter
import com.gij072858.foodbox.core.design.PageTop
import com.gij072858.foodbox.core.design.SectionTitle
import com.gij072858.foodbox.core.design.TopFade
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.remainingText
import com.gij072858.foodbox.core.service.pantry.PantryRules
import com.gij072858.foodbox.feature.shell.PantryItemRoute
import com.gij072858.foodbox.feature.shell.DetailThumbnail
import com.gij072858.foodbox.feature.shell.SharedScopes
import com.gij072858.foodbox.feature.shell.appViewModel
import com.gij072858.foodbox.feature.shell.sharedName
import com.gij072858.foodbox.feature.shell.sharedThumb

internal fun pantryImageKey(id: Long) = "pantry-image-$id"
internal fun pantryNameKey(id: Long) = "pantry-name-$id"

@Composable
fun PantryDetailScreen(route: PantryItemRoute, scopes: SharedScopes) {
    val vm = appViewModel { PantryViewModel(it) }
    val items by vm.inventory.collectAsStateWithLifecycle()
    val item = remember(items, route.id) { items?.firstOrNull { it.id == route.id } }
    val name = item?.name ?: route.name
    val image = route.image.ifEmpty { null }
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val shared = motion == MotionLevel.Full
    val thumbnail = if (route.fromCatalog) DetailThumbnail.Catalog else DetailThumbnail.Pantry
    val list = rememberLazyListState()
    val config = LocalConfiguration.current
    val heroHeight = minOf(config.screenWidthDp * 0.86f, config.screenHeightDp * 0.46f).dp
    val heroPx = with(LocalDensity.current) { heroHeight.toPx().coerceAtLeast(1f) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val titleIndex = if (image == null) 0 else 1
    val titleScrolledAway by remember(titleIndex) { derivedStateOf { list.firstVisibleItemIndex > titleIndex } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(
                top = if (image == null) top + PageTop else 0.dp,
                bottom = bottom + 32.dp,
            ),
        ) {
            if (image != null) {
                item(key = "hero") {
                    DetailHero(
                        image = image,
                        mark = name.take(1),
                        height = heroHeight,
                        offset = { if (shared && list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 0f },
                        modifier = if (shared) Modifier.sharedThumb(scopes, pantryImageKey(route.id), thumbnail) else Modifier,
                    )
                }
            }
            item(key = "title") {
                Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter)) {
                    val titleModifier = if (shared) Modifier.sharedName(scopes, pantryNameKey(route.id)) else Modifier
                    FoodText(name, TypeLevel.Display, titleModifier.semantics { heading() })
                    if (item != null) {
                        val category = listOf(item.category, PantryRules.kindLabel(item))
                            .filter(String::isNotBlank).distinct().joinToString(" · ")
                        Spacer(Modifier.height(4.dp))
                        FoodText(category, TypeLevel.Meta, color = colors.inkMuted)
                    }
                }
            }
            if (item != null) {
                if (item.introWhat.isNotBlank()) {
                    item(key = "intro") {
                        FoodText(item.introWhat, TypeLevel.Body, Modifier.padding(start = PageGutter, end = PageGutter, top = 20.dp))
                    }
                }
                item(key = "stock") {
                    ItemStockSummary(item, Modifier.padding(start = PageGutter, end = PageGutter, top = 24.dp))
                }
                val sections = listOf(
                    "怎么用" to item.introHow,
                    "怎么存" to item.introStore,
                    "小贴士" to item.introTip,
                    "备注" to item.note,
                )
                for ((label, text) in sections) {
                    if (text.isBlank()) continue
                    item(key = label) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter)) {
                            SectionTitle(label)
                            Spacer(Modifier.height(8.dp))
                            FoodText(text, TypeLevel.Body)
                        }
                    }
                }
            } else if (items != null) {
                item(key = "empty") {
                    FoodText("暂无", TypeLevel.Meta, Modifier.padding(start = PageGutter, end = PageGutter, top = 16.dp), color = colors.inkMuted)
                }
            }
        }

        TopFade(alpha = {
            if (image == null || list.firstVisibleItemIndex > 0) 1f
            else (list.firstVisibleItemScrollOffset - heroPx * 0.5f) / (heroPx * 0.3f)
        })
        AnimatedVisibility(
            visible = titleScrolledAway,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = slideInVertically(FoodBoxMotion.offsetSpec(motion)) { -it } + fadeIn(FoodBoxMotion.alphaSpec(motion)),
            exit = slideOutVertically(FoodBoxMotion.offsetSpec(motion)) { -it } + fadeOut(FoodBoxMotion.alphaSpec(motion)),
        ) {
            FrostedGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                backdrop = LocalAmbientBackdrop.current,
                tint = colors.panelTint,
                shadow = false,
                edgeWidth = 0.dp,
            ) {
                Box(
                    Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(horizontal = 80.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    FoodText(name, TypeLevel.Title, maxLines = 1, align = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun ItemStockSummary(item: Item, modifier: Modifier = Modifier) {
    val colors = LocalFoodBoxColors.current
    val now = System.currentTimeMillis() / 1000
    val expiry = PantryRules.expiryLabel(item, now)
    GlassSection(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FoodText("存放位置", TypeLevel.Meta, color = colors.inkMuted)
                FoodText(PantryRules.storageLabel(item.storageLocation), TypeLevel.Title)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FoodText("剩余量", TypeLevel.Meta, color = colors.inkMuted)
                FoodText(item.remainingText().trim(), TypeLevel.Title)
                if (expiry.isNotBlank()) {
                    FoodText(expiry, TypeLevel.Meta, color = colors.pantryExpiryColor(PantryRules.expiryFilter(item, now)))
                }
            }
        }
    }
}
