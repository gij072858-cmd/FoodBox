package com.gij072858.foodbox.feature.recipes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.DetailHero
import com.gij072858.foodbox.core.design.DishTone
import com.gij072858.foodbox.core.design.FavoriteStar
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.Haptic
import com.gij072858.foodbox.core.design.IconTap
import com.gij072858.foodbox.core.design.LiquidGlassSurface
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.SectionTitle
import com.gij072858.foodbox.core.design.TextTap
import com.gij072858.foodbox.core.design.Thumb
import com.gij072858.foodbox.core.design.TopFade
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.feature.recipes.video.InlineVideoViewModel
import com.gij072858.foodbox.feature.recipes.video.VideoBlock
import com.gij072858.foodbox.feature.shell.DetailThumbnail
import com.gij072858.foodbox.feature.shell.LocalOverlay
import com.gij072858.foodbox.feature.shell.LocalToast
import com.gij072858.foodbox.feature.shell.RecipeRoute
import com.gij072858.foodbox.feature.shell.SharedScopes
import com.gij072858.foodbox.feature.shell.ToastEvents
import com.gij072858.foodbox.feature.shell.appViewModel
import com.gij072858.foodbox.feature.shell.markKey
import com.gij072858.foodbox.feature.shell.nameKey
import com.gij072858.foodbox.feature.shell.openExternal
import com.gij072858.foodbox.feature.shell.sharedName
import com.gij072858.foodbox.feature.shell.sharedThumb

/** 顶部照片高 = 屏宽 × 1.05 */
private const val HERO_RATIO = 1.05f

/**
 * 菜式详情：全宽照片从列表缩略图放大推入，滚动时 0.5 倍视差；
 * 照片滚走后浮出粘性毛玻璃头与顶部渐隐遮罩。
 */
@Composable
fun RecipeDetailScreen(
    route: RecipeRoute,
    scopes: SharedScopes,
) {
    val vm = appViewModel(key = "detail-${route.id}") { RecipeDetailViewModel(it, route.id) }
    val actions = appViewModel { RecipesViewModel(it) }
    ToastEvents(actions.events)
    val detail by vm.detail.collectAsStateWithLifecycle()
    val overlay = LocalOverlay.current
    val toast = LocalToast.current
    val context = LocalContext.current
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = rememberLazyListState()
    val heroHeight = (LocalConfiguration.current.screenWidthDp * HERO_RATIO).dp
    val heroPx = with(LocalDensity.current) { heroHeight.toPx() }
    // 照片滚走七成后浮出粘性头
    val stuck by remember(heroPx) {
        derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > heroPx * 0.7f }
    }
    val d = detail
    // 列表带来的类别与照片优先，保证共享元素首帧一致；直达时按详情推断
    val tone = DishTone.entries.firstOrNull { it.name == route.tone }
        ?: d?.let { DishTone.of(it.recipe.mainCategory) }
        ?: DishTone.Other
    val hero = route.image.ifEmpty { null } ?: d?.heroImage
    val video = appViewModel(key = "video-${route.id}") { InlineVideoViewModel(it) }.controller
    val sourceUrl = d?.sourceUrl.orEmpty()
    SideEffect {
        video.onFailure = {
            toast.show("视频无法内嵌播放，已转到浏览器")
            if (!openExternal(context, sourceUrl)) toast.show("没有可打开链接的应用")
        }
    }
    // 视频位所在的标题项滚出屏幕时暂停；全屏时不干预
    val headGone by remember { derivedStateOf { list.firstVisibleItemIndex > 1 } }
    LaunchedEffect(headGone) {
        if (headGone && !video.fullscreen) video.pause()
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(bottom = bottom + 112.dp),
        ) {
            item(key = "hero", contentType = "hero") {
                DetailHero(
                    image = hero,
                    mark = tone.mark,
                    height = heroHeight,
                    offset = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else heroPx },
                    modifier = Modifier.sharedThumb(scopes, markKey(route.id), DetailThumbnail.Recipe),
                )
            }
            item(key = "head", contentType = "head") {
                Column(Modifier.padding(horizontal = 24.dp)) {
                    if (d != null && d.label.isNotEmpty()) {
                        FoodText(d.label, TypeLevel.Meta, color = colors.inkMuted)
                        Spacer(Modifier.height(4.dp))
                    }
                    FoodText(d?.recipe?.name ?: route.name, TypeLevel.Display, Modifier.sharedName(scopes, nameKey(route.id)))
                    if (d != null) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FoodText(d.meta, TypeLevel.Meta, color = colors.inkMuted)
                            if (d.season.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                SoftTag(if (d.inSeason) "当季" else d.season, active = d.inSeason)
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        NutritionStrip(d.nutrition, d.requiredHave, d.requiredTotal, d.pantryOff)
                        if (d.sourceUrl.isNotEmpty()) {
                            Spacer(Modifier.height(24.dp))
                            if (d.videoSupported) {
                                VideoBlock(
                                    c = video,
                                    pageUrl = d.sourceUrl,
                                    title = d.recipe.name,
                                    cover = hero,
                                    onFullscreen = { overlay.enterFullscreen(video) },
                                )
                            } else {
                                SoftAction("打开来源", FoodBoxIcons.External) {
                                    if (!openExternal(context, d.sourceUrl)) toast.show("没有可打开链接的应用")
                                }
                            }
                        }
                    }
                }
            }
            if (d != null) {
                item(key = "ing-title", contentType = "title") {
                    Column(Modifier.padding(horizontal = 24.dp)) {
                        SectionTitle("食材") {
                            if (!d.pantryOff && d.requiredTotal > 0) {
                                FoodText("${d.requiredHave}/${d.requiredTotal}", TypeLevel.Meta, color = colors.inkFaint)
                            }
                            if (d.missing.isNotEmpty()) {
                                TextTap(
                                    "补 ${d.missing.size} 样",
                                    { actions.addMissingToShopping(d.recipe, d.missing) },
                                    level = TypeLevel.Meta,
                                    color = colors.ink,
                                    haptic = Haptic.Strong,
                                )
                            }
                        }
                    }
                }
                itemsIndexed(d.lines, key = { i, l -> "ing-$i-${l.name}" }, contentType = { _, _ -> "ing" }) { _, l ->
                    IngredientRow(l)
                }
                item(key = "step-title", contentType = "title") {
                    Column(Modifier.padding(horizontal = 24.dp)) { SectionTitle("步骤") }
                }
                itemsIndexed(d.steps, key = { _, s -> "step-${s.index}" }, contentType = { _, _ -> "step" }) { i, s ->
                    StepRow(s)
                    if (i < d.steps.lastIndex) HairlineDivider(Modifier.padding(start = 56.dp, end = 24.dp))
                }
            }
        }

        // 照片滚走后淡入的顶部渐隐遮罩
        TopFade(alpha = {
            if (list.firstVisibleItemIndex > 0) 1f else ((list.firstVisibleItemScrollOffset - heroPx * 0.5f) / (heroPx * 0.3f))
        })

        // 粘性毛玻璃头：菜名 + 「+ 掌序」
        AnimatedVisibility(
            visible = stuck && d != null,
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
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 72.dp, end = 12.dp)
                        .height(60.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FoodText(d?.recipe?.name.orEmpty(), TypeLevel.Title, Modifier.weight(1f), maxLines = 1)
                    if (video.player != null) {
                        IconTap(if (video.playing) FoodBoxIcons.Pause else FoodBoxIcons.Play, video::toggle)
                    }
                    IconTap(
                        if (d?.inSchedule == true) FoodBoxIcons.Check else FoodBoxIcons.Plus,
                        { actions.toggleSchedule(route.id) },
                        haptic = Haptic.Strong,
                    )
                }
            }
        }
        // 底部操作条：液态玻璃双元胶囊。主段「加入掌序」叠一层极淡暖色，副段收藏 / 更多
        if (d != null) {
            LiquidGlassSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottom + 16.dp)
                    .height(56.dp),
                backdrop = LocalAmbientBackdrop.current,
            ) {
                Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    // 掌序加号：未加入为暖色浅底 + 加号，已加入为淡墨底 + 勾；再点一次移出
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (d.inSchedule) colors.hairline else colors.accentSoft)
                            .springClickable(shape = CircleShape, haptic = Haptic.Strong) { actions.toggleSchedule(route.id) },
                        contentAlignment = Alignment.Center,
                    ) {
                        FoodIcon(if (d.inSchedule) FoodBoxIcons.Check else FoodBoxIcons.Plus, size = 20.dp, tint = colors.ink)
                    }
                    Spacer(Modifier.width(4.dp))
                    FavoriteStar(d.favorite, { actions.toggleFavorite(route.id) })
                }
            }
        }
    }
}

/** 纯文字小标：当季为墨色，非当季为浅墨，无底色 */
@Composable
private fun SoftTag(text: String, active: Boolean) {
    val colors = LocalFoodBoxColors.current
    FoodText(text, TypeLevel.Meta, color = if (active) colors.ink else colors.inkFaint, maxLines = 1)
}

/** 毛玻璃短操作胶囊：线性图标 + 短词，墨色 */
@Composable
private fun SoftAction(label: String, icon: Int, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    FrostedGlassSurface(
        modifier = Modifier
            .height(40.dp)
            .springClickable(shape = CircleShape, onClick = onClick),
        shape = CircleShape,
        backdrop = LocalAmbientBackdrop.current,
        shadow = false,
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FoodIcon(icon, size = 15.dp, tint = colors.ink)
            Spacer(Modifier.width(6.dp))
            FoodText(label, TypeLevel.Meta, color = colors.ink, maxLines = 1)
        }
    }
}

/**
 * 一行食材：名称左、用量右（等宽数字）。
 * 缺的是要关注的，保持墨色全亮；在库的退为浅墨并在行尾给细勾。可选料名称后跟「可选」。
 */
@Composable
private fun IngredientRow(l: IngredientLine) {
    val colors = LocalFoodBoxColors.current
    val owned = l.have == true
    val nameColor = when {
        owned -> colors.inkMuted
        l.optional -> colors.inkMuted
        else -> colors.ink
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            FoodText(l.name, TypeLevel.Body, color = nameColor, maxLines = 1)
            if (l.optional) {
                Spacer(Modifier.width(8.dp))
                FoodText("可选", TypeLevel.Micro, color = colors.inkFaint, maxLines = 1)
            }
        }
        FoodText(l.amount, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        if (l.have != null) {
            Box(Modifier.width(28.dp), contentAlignment = Alignment.CenterEnd) {
                if (owned) FoodIcon(FoodBoxIcons.Check, size = 14.dp, tint = colors.inkFaint)
            }
        }
    }
}

/** 等宽两位序号（浅墨，与正文首行对齐）+ 正文 + 一行附注 */
@Composable
private fun StepRow(s: StepLine) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        FoodText(
            s.index.toString().padStart(2, '0'),
            TypeLevel.Meta,
            Modifier.width(32.dp).padding(top = 3.dp),
            color = colors.inkFaint,
        )
        Column(Modifier.weight(1f)) {
            FoodText(s.text, TypeLevel.Body)
            // 只留完成标志与时长，不显示灶台 / 案板这类资源标
            val notes = listOfNotNull(s.cue.ifEmpty { null }, s.minutes.ifEmpty { null })
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FoodText(notes.joinToString(" · "), TypeLevel.Meta, color = colors.inkMuted)
            }
        }
    }
}
