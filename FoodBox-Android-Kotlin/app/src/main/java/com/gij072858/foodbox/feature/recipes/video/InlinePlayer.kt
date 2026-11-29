package com.gij072858.foodbox.feature.recipes.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil3.compose.AsyncImage
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.Haptic
import com.gij072858.foodbox.core.design.IconTap
import com.gij072858.foodbox.core.design.LiquidGlassSurface
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.TextTap
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.MotionLevel
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay

/**
 * 详情页的视频位：16:9 封面卡（菜式照片压暗 + 中心液态玻璃播放钮）→ 原地解析 → 同一块出画面。
 * 播放框嵌在页面里随列表滚动；全屏时画面交给壳级全屏层，这里只留黑底占位。
 */
@Composable
fun VideoBlock(
    c: InlineVideoController,
    pageUrl: String,
    title: String,
    cover: String?,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = LocalMotionLevel.current
    AnimatedContent(
        targetState = c.state is InlineState.Ready,
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopStart,
        transitionSpec = {
            (
                fadeIn(FoodBoxMotion.alphaSpec(motion)) +
                    scaleIn(FoodBoxMotion.spatial(motion), initialScale = 0.94f, transformOrigin = TransformOrigin(0f, 0f))
                ) togetherWith fadeOut(FoodBoxMotion.alphaSpec(motion)) using
                SizeTransform(clip = false) { _, _ -> FoodBoxMotion.spatial(motion) }
        },
        label = "videoBlock",
    ) { ready ->
        if (ready) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black),
            ) {
                PlayerFrame(
                    c = c,
                    expanded = false,
                    showSurface = !c.fullscreen,
                    onToggleFullscreen = onFullscreen,
                    onClose = c::close,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            VideoCover(cover, resolving = c.state is InlineState.Resolving) { c.start(pageUrl, title) }
        }
    }
}

/** 封面卡：照片压暗 30%，中心液态玻璃播放钮（解析中换旋转弧），左下「B 站 · 播放」 */
@Composable
private fun VideoCover(cover: String?, resolving: Boolean, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val shape = RoundedCornerShape(24.dp)
    val white = Color.White
    val frame = rememberLayerBackdrop()
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(if (cover != null) Color.Black else colors.accent)
            .springClickable(shape = shape, enabled = !resolving, onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(frame),
        ) {
            if (cover != null) {
                AsyncImage(model = cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f)))
            }
        }
        LiquidGlassSurface(
            modifier = Modifier
                .align(Alignment.Center)
                .size(64.dp),
            backdrop = frame,
            tint = white.copy(alpha = 0.14f),
        ) {
            if (resolving) ResolvingArc(22.dp, color = white) else FoodIcon(FoodBoxIcons.Play, size = 24.dp, tint = white)
        }
        FoodText(
            if (resolving) "解析中" else "B 站 · 播放",
            TypeLevel.Meta,
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = 14.dp),
            color = white,
            maxLines = 1,
        )
    }
}

/** 细线旋转弧；关闭动效时静止 */
@Composable
fun ResolvingArc(size: Dp, color: Color = LocalFoodBoxColors.current.ink) {
    val motion = LocalMotionLevel.current
    val angle = if (motion == MotionLevel.Off) {
        0f
    } else {
        val t = rememberInfiniteTransition(label = "arc")
        val a by t.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
            label = "arcAngle",
        )
        a
    }
    Canvas(Modifier.size(size)) {
        val stroke = 1.75.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(color.copy(alpha = 0.22f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(color, angle, 100f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/**
 * 画面 + 控件。控件画在画面自己的背景源上：毛玻璃条与液态玻璃钮模糊的是视频本身。
 * 点画面显隐控件，播放中 3 秒无操作自动隐藏。
 */
@Composable
fun PlayerFrame(
    c: InlineVideoController,
    expanded: Boolean,
    showSurface: Boolean,
    onToggleFullscreen: () -> Unit,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val motion = LocalMotionLevel.current
    val video = rememberLayerBackdrop()
    var controls by remember { mutableStateOf(true) }
    var scrub by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(controls, c.playing, scrub) {
        if (controls && c.playing && scrub < 0f) {
            delay(3000)
            controls = false
        }
    }
    val white = Color.White

    Box(
        modifier
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdrop(video),
            contentAlignment = Alignment.Center,
        ) {
            val p = c.player
            // 纹理视图：能被圆角裁剪，也能被背景源录制给玻璃取样
            if (p != null && showSurface) {
                PlayerSurface(player = p, modifier = Modifier.aspectRatio(c.aspect), surfaceType = SURFACE_TYPE_TEXTURE_VIEW)
            }
        }
        AnimatedVisibility(
            visible = controls,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(FoodBoxMotion.alphaSpec(motion)),
            exit = fadeOut(FoodBoxMotion.alphaSpec(motion)),
        ) {
            Box(Modifier.fillMaxSize().then(if (expanded) Modifier.safeDrawingPadding() else Modifier)) {
                if (expanded && c.title.isNotEmpty()) {
                    FoodText(
                        c.title,
                        TypeLevel.Body,
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        color = white,
                        maxLines = 1,
                    )
                }
                if (onClose != null) {
                    FrostedGlassSurface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(34.dp)
                            .springClickable(shape = CircleShape, onClick = onClose),
                        shape = CircleShape,
                        backdrop = video,
                        tint = white.copy(alpha = 0.10f),
                        shadow = false,
                        contentAlignment = Alignment.Center,
                    ) {
                        FoodIcon(FoodBoxIcons.Close, size = 15.dp, tint = white)
                    }
                }
                LiquidGlassSurface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(if (expanded) 64.dp else 52.dp)
                        .springClickable(shape = CircleShape, haptic = Haptic.Strong) { c.toggle() },
                    backdrop = video,
                    tint = white.copy(alpha = 0.10f),
                ) {
                    FoodIcon(if (c.playing) FoodBoxIcons.Pause else FoodBoxIcons.Play, size = 22.dp, tint = white)
                }
                FrostedGlassSurface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp)
                        .height(44.dp),
                    shape = RoundedCornerShape(22.dp),
                    backdrop = video,
                    tint = Color.Black.copy(alpha = 0.30f),
                    shadow = false,
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val shown = if (scrub >= 0f) (scrub * c.duration).toLong() else c.position
                    Row(
                        Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FoodText(clock(shown), TypeLevel.Meta, color = white)
                        Spacer(Modifier.width(10.dp))
                        SeekBar(
                            fraction = if (c.duration > 0) shown.toFloat() / c.duration else 0f,
                            onScrub = { scrub = it },
                            onCommit = { f ->
                                c.seekTo((f * c.duration).toLong())
                                scrub = -1f
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(10.dp))
                        FoodText(clock(c.duration), TypeLevel.Meta, color = white.copy(alpha = 0.7f))
                        if (expanded) {
                            Spacer(Modifier.width(4.dp))
                            TextTap("-10s", { c.seekBy(-10_000) }, color = white, level = TypeLevel.Meta)
                            TextTap("+10s", { c.seekBy(10_000) }, color = white, level = TypeLevel.Meta)
                        }
                        IconTap(
                            if (expanded) FoodBoxIcons.FullscreenExit else FoodBoxIcons.Fullscreen,
                            onToggleFullscreen,
                            tint = white,
                            size = 18.dp,
                        )
                    }
                }
            }
        }
    }
}

/** 细线进度条：点按跳转，横向拖动定位，松手提交 */
@Composable
private fun SeekBar(fraction: Float, onScrub: (Float) -> Unit, onCommit: (Float) -> Unit, modifier: Modifier = Modifier) {
    var drag by remember { mutableFloatStateOf(0f) }
    Canvas(
        modifier
            .height(32.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> onCommit((o.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        drag = (o.x / size.width).coerceIn(0f, 1f)
                        onScrub(drag)
                    },
                    onDragEnd = { onCommit(drag) },
                    onDragCancel = { onCommit(drag) },
                ) { change, _ ->
                    change.consume()
                    drag = (change.position.x / size.width).coerceIn(0f, 1f)
                    onScrub(drag)
                }
            },
    ) {
        val y = size.height / 2
        val stroke = 2.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Round)
        val x = size.width * fraction.coerceIn(0f, 1f)
        drawLine(Color.White, Offset(0f, y), Offset(x, y), stroke, StrokeCap.Round)
        drawCircle(Color.White, 5.dp.toPx(), Offset(x, y))
    }
}

internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
