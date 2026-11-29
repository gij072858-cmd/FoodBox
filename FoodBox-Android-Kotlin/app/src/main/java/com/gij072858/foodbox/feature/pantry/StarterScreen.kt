package com.gij072858.foodbox.feature.pantry

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.gij072858.foodbox.core.design.BottomFloat
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.GlassButton
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.SubPage
import com.gij072858.foodbox.core.design.TextTap
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.StarterPack
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 新手包：顶部横滑地域照片卡选模板 → 下方照片格逐样挑。
 * 常备默认全选，可选默认不选；点格子切换。已在库的压暗标「已有」，不可点。
 * 底部玻璃按钮显示实际入库数量。
 */
@Composable
fun StarterScreen(onBack: () -> Unit) {
    val vm = appViewModel { PantryViewModel(it) }
    ToastEvents(vm.events)
    val packs by vm.packs.collectAsStateWithLifecycle()
    val owned by vm.ownedNames.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val pack = packs.getOrNull(selected)
    var picks by remember(pack?.id) { mutableStateOf(pack?.core?.toSet() ?: emptySet()) }
    val colors = LocalFoodBoxColors.current
    val count = picks.count { it !in owned }

    SubPage(
        title = "新手包",
        subtitle = "选一个口味，再挑要的",
        onBack = onBack,
        bottomExtra = 104.dp,
        overlay = {
            if (pack != null) {
                BottomFloat {
                    GlassButton(
                        label = if (count == 0) "先挑几样" else "加入 $count 样",
                        icon = if (count == 0) null else FoodBoxIcons.Plus,
                        enabled = count > 0,
                        onClick = {
                            vm.addNames(picks)
                            onBack()
                        },
                    )
                }
            }
        },
    ) {
        item(key = "regions", contentType = "regions") {
            RegionStrip(packs, selected, vm::imageOf) { selected = it }
        }
        if (pack == null) {
            item(key = "none") { FoodText("暂无", TypeLevel.Meta, color = colors.inkMuted) }
            return@SubPage
        }
        item(key = "core-head", contentType = "head") {
            GroupHead("常备", pack.core, picks, owned) { all ->
                picks = if (all) picks + pack.core else picks - pack.core.toSet()
            }
        }
        tileRows("core", pack.core, picks, owned, vm::imageOf) { n -> picks = picks.toggle(n) }
        if (pack.optional.isNotEmpty()) {
            item(key = "opt-head", contentType = "head") {
                GroupHead("可选", pack.optional, picks, owned) { all ->
                    picks = if (all) picks + pack.optional else picks - pack.optional.toSet()
                }
            }
            tileRows("opt", pack.optional, picks, owned, vm::imageOf) { n -> picks = picks.toggle(n) }
        }
    }
}

private fun Set<String>.toggle(n: String) = if (n in this) this - n else this + n

private val RegionCardWidth = 148.dp
private val RegionCardHeight = 104.dp
private val RegionCardGap = 10.dp
private val RegionCardShape = RoundedCornerShape(20.dp)

/**
 * 地域照片卡：一条白描边随选中位置横移，跟卡片共用滚动坐标。
 * 未滑到尽头时右缘渐隐，提示右边还有。
 */
@Composable
private fun RegionStrip(packs: List<StarterPack>, selected: Int, image: (String) -> String?, onPick: (Int) -> Unit) {
    val scroll = rememberScrollState()
    val position by animateFloatAsState(
        targetValue = selected.toFloat(),
        animationSpec = if (LocalMotionLevel.current == MotionLevel.Off) snap()
        else tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "regionSelection",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (scroll.canScrollForward) {
                    drawRect(
                        brush = Brush.horizontalGradient(0.80f to Color.Transparent, 1f to Color.Black),
                        blendMode = BlendMode.DstOut,
                    )
                }
            }
            .horizontalScroll(scroll),
    ) {
        // 各包共有的底料（大米、盐）不当封面，取本地域独有的第一样有图的
        val shared = remember(packs) {
            packs.map { (it.core + it.optional).toSet() }.reduceOrNull { a, b -> a intersect b }.orEmpty()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(RegionCardGap)) {
            packs.forEachIndexed { i, p ->
                val cover = remember(p.id, shared) {
                    (p.core + p.optional).filter { it !in shared }.firstNotNullOfOrNull(image)
                        ?: p.core.firstNotNullOfOrNull(image)
                }
                RegionCard(
                    name = p.region,
                    caption = "${p.core.size + p.optional.size} 样",
                    cover = cover,
                    on = i == selected,
                    modifier = Modifier.graphicsLayer {
                        val distance = abs(position - i).coerceAtMost(1f)
                        alpha = 1f - 0.45f * distance
                    },
                    onClick = { onPick(i) },
                )
            }
            Spacer(Modifier.width(14.dp))
        }
        if (selected in packs.indices) {
            Box(
                Modifier
                    .size(RegionCardWidth, RegionCardHeight)
                    .offset {
                        val step = RegionCardWidth.roundToPx() + RegionCardGap.roundToPx()
                        IntOffset((position * step).roundToInt(), 0)
                    }
                    .border(2.5.dp, Color.White, RegionCardShape),
            )
        }
    }
}

@Composable
private fun RegionCard(
    name: String,
    caption: String,
    cover: String?,
    on: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalFoodBoxColors.current
    Box(
        modifier
            .size(RegionCardWidth, RegionCardHeight)
            .clip(RegionCardShape)
            .background(colors.hairline)
            .semantics { selected = on }
            .springClickable(shape = RegionCardShape, onClick = onClick),
    ) {
        if (cover != null) {
            AsyncImage(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            FoodText(name, TypeLevel.Headline, color = if (cover != null) Color.White else colors.ink, maxLines = 1)
            FoodText(caption, TypeLevel.Micro, color = if (cover != null) Color.White.copy(alpha = 0.8f) else colors.inkMuted, maxLines = 1)
        }
    }
}

/** 分组头：组名 + 已选数 + 全选 / 清空 */
@Composable
private fun GroupHead(
    title: String,
    names: List<String>,
    picks: Set<String>,
    owned: Set<String>,
    onAll: (Boolean) -> Unit,
) {
    val colors = LocalFoodBoxColors.current
    val free = names.filter { it !in owned }
    val chosen = free.count { it in picks }
    val allOn = free.isNotEmpty() && chosen == free.size
    Spacer(Modifier.height(28.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            FoodText(title, TypeLevel.Title)
            FoodText("已选 $chosen/${free.size}", TypeLevel.Meta, color = colors.inkMuted)
        }
        if (free.isNotEmpty()) TextTap(if (allOn) "清空" else "全选", { onAll(!allOn) }, level = TypeLevel.Body)
    }
    Spacer(Modifier.height(10.dp))
}

/** 三列照片格，按行放进列表以保持惰性 */
private fun androidx.compose.foundation.lazy.LazyListScope.tileRows(
    prefix: String,
    names: List<String>,
    picks: Set<String>,
    owned: Set<String>,
    image: (String) -> String?,
    onToggle: (String) -> Unit,
) {
    val rows = names.chunked(3)
    rows.forEachIndexed { r, line ->
        item(key = "$prefix-row-$r-${line.first()}", contentType = "tiles") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                line.forEach { n ->
                    PickTile(n, image(n), picked = n in picks, owned = n in owned, Modifier.weight(1f)) { onToggle(n) }
                }
                repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * 一格食材：照片 + 底部名称。选中全亮，右上白底墨勾；未选压暗，右上细描边加号；
 * 已在库压得更暗并标「已有」。
 */
@Composable
private fun PickTile(name: String, image: String?, picked: Boolean, owned: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val shape = RoundedCornerShape(18.dp)
    val fade by animateFloatAsState(
        when {
            owned -> 0.35f
            picked -> 1f
            else -> 0.5f
        },
        spring(dampingRatio = 1f, stiffness = 500f),
        label = "tileFade",
    )
    val badge by animateFloatAsState(if (picked) 1f else 0.8f, spring(dampingRatio = 0.45f, stiffness = 700f), label = "badge")
    Box(
        modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(colors.hairline)
            .springClickable(shape = shape, enabled = !owned, onClick = onClick),
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade }) {
            if (image != null) {
                AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                FoodText(name.take(1), TypeLevel.Display, Modifier.align(Alignment.Center), color = colors.inkFaint)
            }
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))))
        }
        FoodText(
            name,
            TypeLevel.Meta,
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
            color = Color.White,
            maxLines = 1,
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(24.dp)
                .graphicsLayer {
                    scaleX = badge
                    scaleY = badge
                }
                .clip(CircleShape)
                .then(
                    if (picked) {
                        Modifier
                            .border(0.75.dp, Color.White.copy(alpha = 0.95f), CircleShape)
                            .background(Color.White.copy(alpha = 0.94f))
                    } else {
                        Modifier
                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)),
                                ),
                            )
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                owned -> FoodText("有", TypeLevel.Micro, color = Color.White)
                // 加粗版勾 / 加号：尺寸不变，叠一层稍大的同色图标加粗笔画
                picked -> BoldGlyph(FoodBoxIcons.Check, 14.dp, Color(0xFF1A1412))
                else -> BoldGlyph(FoodBoxIcons.Plus, 14.dp, Color.White)
            }
        }
    }
}

/** 尺寸不变、笔画加粗：原图标叠一层 1.05 倍放大 + 少许偏移的同色图标 */
@Composable
private fun BoldGlyph(icon: Int, size: androidx.compose.ui.unit.Dp, tint: Color) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        repeat(2) { i ->
            FoodIcon(icon, Modifier.graphicsLayer {
                scaleX = 1f + i * 0.06f
                scaleY = 1f + i * 0.06f
            }, size = size, tint = tint)
        }
    }
}
