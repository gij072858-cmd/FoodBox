package com.gij072858.foodbox.feature.pantry

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.IconTap
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.SearchCapsule
import com.gij072858.foodbox.core.design.SubPage
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.feature.shell.LocalOverlay
import com.gij072858.foodbox.feature.shell.DetailThumbnail
import com.gij072858.foodbox.feature.shell.PantryItemRoute
import com.gij072858.foodbox.feature.shell.SharedScopes
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel
import com.gij072858.foodbox.feature.shell.sharedName
import com.gij072858.foodbox.feature.shell.sharedThumb
import kotlinx.coroutines.launch

/**
 * 系统食材目录：通铺细线清单 + 右侧竖向分类索引（按住滑动跳转，中间浮出分类名）。
 * 行只有缩略图、名称和行尾 + / 勾；分类名只在分区标题出现一次。
 */
@Composable
fun CatalogScreen(scopes: SharedScopes, onBack: () -> Unit, onOpenItem: (PantryItemRoute) -> Unit) {
    val vm = appViewModel { PantryViewModel(it) }
    ToastEvents(vm.events)
    val sections by vm.catalogSections.collectAsStateWithLifecycle()
    val query by vm.catalogQuery.collectAsStateWithLifecycle()
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val colors = LocalFoodBoxColors.current
    val overlay = LocalOverlay.current

    // 每个分区标题在列表中的下标：页标题项 + 搜索项占前 2 个
    val anchors = remember(sections) {
        var i = 2
        sections.map { s -> i.also { i += 1 + s.rows.size } }
    }
    val total = remember(sections) { sections.sumOf { it.rows.size } }
    var picking by remember { mutableIntStateOf(-1) }

    SubPage(
        title = "目录",
        subtitle = "$total 样",
        onBack = onBack,
        state = state,
        overlay = {
            if (sections.size > 1 && query.isEmpty()) {
                IndexRail(
                    marks = sections.map { it.name.take(1) },
                    onPick = { i ->
                        picking = i
                        if (i >= 0) scope.launch { state.scrollToItem(anchors[i]) }
                    },
                )
                PickBubble(sections.getOrNull(picking)?.name)
            }
        },
    ) {
        item(key = "tools", contentType = "tools") {
            SearchCapsule(query, { vm.catalogQuery.value = it }, "搜索食材", Modifier.fillMaxWidth().padding(end = 16.dp))
            Spacer(Modifier.height(4.dp))
        }
        for (s in sections) {
            item(key = "sec-${s.name}", contentType = "section") {
                Row(Modifier.padding(top = 24.dp, bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
                    FoodText(s.name, TypeLevel.Title)
                    Spacer(Modifier.width(8.dp))
                    FoodText("${s.rows.size}", TypeLevel.Meta, Modifier.padding(bottom = 3.dp), color = colors.inkFaint)
                }
            }
            items(s.rows, key = { "row-${it.name}" }, contentType = { "row" }) { r ->
                CatalogRowView(
                    r,
                    scopes,
                    onAdd = { vm.addFromCatalog(r.name) },
                    onOpen = {
                        r.itemId?.let { id ->
                            onOpenItem(PantryItemRoute(id, r.name, r.image.orEmpty(), fromCatalog = true))
                        }
                    },
                    onAdjust = {
                        r.itemId?.let { id ->
                            overlay.showSheet { ItemQuantitySheet(vm, id, onClose = overlay::hideSheet) }
                        }
                    },
                )
                HairlineDivider(Modifier.padding(start = 58.dp, end = 16.dp))
            }
        }
    }
}

/**
 * 未在库点整行或加号入库；已在库点整行阅读详情，行尾勾打开库存操作。
 * 切换时只做一次弹簧放大，不用 AnimatedContent。
 */
@Composable
private fun CatalogRowView(r: CatalogRow, scopes: SharedScopes, onAdd: () -> Unit, onOpen: () -> Unit, onAdjust: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val pop = remember { Animatable(1f) }
    var last by remember { mutableStateOf(r.owned) }
    LaunchedEffect(r.owned) {
        if (r.owned == last) return@LaunchedEffect
        last = r.owned
        if (motion == MotionLevel.Off) return@LaunchedEffect
        pop.snapTo(0.5f)
        pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 700f))
    }
    val tap = if (r.owned) onOpen else onAdd
    val sharedId = r.itemId.takeIf { motion == MotionLevel.Full }
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            .springClickable(onClick = tap)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val imageModifier = if (sharedId == null || r.image == null) Modifier
            else Modifier.sharedThumb(scopes, pantryImageKey(sharedId), DetailThumbnail.Catalog)
        Thumb(r.image, imageModifier.size(DetailThumbnail.Catalog.size), corner = DetailThumbnail.Catalog.corner, mark = r.name.take(1))
        Spacer(Modifier.width(14.dp))
        FoodText(
            r.name,
            TypeLevel.Body,
            Modifier.weight(1f).then(
                if (sharedId == null) Modifier else Modifier.sharedName(scopes, pantryNameKey(sharedId)),
            ),
            color = if (r.owned) colors.inkMuted else colors.ink,
            maxLines = 1,
        )
        IconTap(
            if (r.owned) FoodBoxIcons.Check else FoodBoxIcons.Plus,
            if (r.owned) onAdjust else onAdd,
            Modifier
                .semantics {
                    role = Role.Button
                    contentDescription = if (r.owned) "调整${r.name}库存" else "添加${r.name}"
                }
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
            tint = if (r.owned) colors.inkFaint else colors.ink,
        )
    }
}

/** 右侧竖向索引：每个分类取首字；按住上下滑动逐段跳转并给轻触感，松手隐去气泡 */
@Composable
private fun BoxScope.IndexRail(marks: List<String>, onPick: (Int) -> Unit) {
    val colors = LocalFoodBoxColors.current
    val haptic = LocalHapticFeedback.current
    var current by remember { mutableIntStateOf(-1) }
    var railHeight by remember { mutableIntStateOf(1) }
    fun pick(y: Float) {
        val i = (y / railHeight * marks.size).toInt().coerceIn(0, marks.lastIndex)
        if (i != current) {
            current = i
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onPick(i)
        }
    }
    fun release() {
        current = -1
        onPick(-1)
    }
    Column(
        Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 2.dp)
            .width(24.dp)
            // 记录索引高度（px），按比例换算下标
            .onSizeChanged { railHeight = it.height.coerceAtLeast(1) }
            .pointerInput(marks) {
                detectVerticalDragGestures(
                    onDragStart = { pick(it.y) },
                    onDragEnd = { release() },
                    onDragCancel = { release() },
                ) { change, _ -> pick(change.position.y) }
            }
            .pointerInput(marks) {
                detectTapGestures(onPress = {
                    pick(it.y)
                    tryAwaitRelease()
                    release()
                })
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        marks.forEachIndexed { i, m ->
            FoodText(
                m,
                TypeLevel.Micro,
                Modifier.padding(vertical = 3.dp),
                color = if (i == current) colors.ink else colors.inkFaint,
                align = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

/** 拖动索引时屏幕中央浮出的分类名 */
@Composable
private fun BoxScope.PickBubble(name: String?) {
    val colors = LocalFoodBoxColors.current
    var shown by remember { mutableStateOf("") }
    if (name != null) shown = name
    AnimatedVisibility(
        visible = name != null,
        modifier = Modifier.align(Alignment.Center),
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        FrostedGlassSurface(
            modifier = Modifier.size(96.dp),
            shape = CircleShape,
            backdrop = LocalAmbientBackdrop.current,
            tint = colors.panelTint,
            contentAlignment = Alignment.Center,
        ) {
            FoodText(shown, TypeLevel.Title, maxLines = 1)
        }
    }
}
