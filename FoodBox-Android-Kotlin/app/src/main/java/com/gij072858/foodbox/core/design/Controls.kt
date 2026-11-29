package com.gij072858.foodbox.core.design

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kyant.backdrop.Backdrop
import kotlin.math.roundToInt

/** 一级页底部要让出的高度：悬浮胶囊 60 + 上下留白 */
val NavClearance = 108.dp

/** 全部页面统一的顶部留白（状态栏之下）与左右边距 */
val PageTop = 68.dp
val PageGutter = 24.dp

/** 全部行统一高度：动作行、开关行、选择行、展开行 */
val RowHeight = 56.dp

/** 分区标题：留白 + Headline，不加容器；trailing 放右侧短操作词 */
@Composable
fun SectionTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Spacer(Modifier.height(32.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FoodText(text, TypeLevel.Headline, Modifier.weight(1f))
        trailing?.invoke()
    }
    Spacer(Modifier.height(4.dp))
}

/** 整行可点的动作行：Body 标签，右侧可带当前值（Meta 淡墨），56dp 高 */
@Composable
fun ActionRow(label: String, onClick: () -> Unit, value: String = "", enabled: Boolean = true) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .semantics { role = Role.Button }
            .springClickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodText(label, TypeLevel.Body, Modifier.weight(1f), color = if (enabled) colors.ink else colors.inkFaint, maxLines = 1)
        if (value.isNotEmpty()) {
            FoodText(value, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
            Spacer(Modifier.width(4.dp))
        }
        FoodIcon(FoodBoxIcons.Chevron, size = 18.dp, tint = colors.inkFaint)
    }
}

/** 兼容旧调用：尾随 lambda 写法 */
@Composable
fun ActionRow(label: String, value: String = "", onClick: () -> Unit) = ActionRow(label, onClick, value)

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .semantics { role = Role.Switch }
            .springClickable { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodText(label, TypeLevel.Body, Modifier.weight(1f), maxLines = 1)
        CapsuleSwitch(checked)
    }
}

/** 胶囊开关（白名单形状） */
@Composable
fun CapsuleSwitch(checked: Boolean) {
    val colors = LocalFoodBoxColors.current
    val t by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = FoodBoxMotion.spatial(LocalMotionLevel.current),
        label = "switch",
    )
    val c = t.coerceIn(0f, 1f)
    Box(
        Modifier
            .width(44.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(lerp(colors.hairline, colors.indicator, c))
            .padding(3.dp),
    ) {
        Box(
            Modifier
                .offset { IntOffset((t * 18.dp.toPx()).roundToInt(), 0) }
                .size(20.dp)
                .clip(CircleShape)
                .background(lerp(colors.inkFaint, colors.onIndicator, c)),
        )
    }
}

/** 单选分段：标签在上，下方玻璃滑块分段 */
@Composable
fun ChoiceRow(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        FormLabel(label)
        SlideSegment(options, selected, onSelect, compact = true)
    }
}

/** 页内毛玻璃搜索条；采样环境光背景源 */
@Composable
fun SearchCapsule(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalFoodBoxColors.current
    val type = LocalFoodBoxType.current
    FrostedGlassSurface(
        modifier = modifier.height(40.dp),
        shape = CircleShape,
        backdrop = LocalAmbientBackdrop.current,
        shadow = false,
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoodIcon(FoodBoxIcons.Search, size = 18.dp, tint = colors.inkMuted)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) FoodText(placeholder, TypeLevel.Body, color = colors.inkFaint, maxLines = 1)
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = type.body.copy(color = colors.ink),
                    cursorBrush = SolidColor(colors.ink),
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    Modifier
                        .size(32.dp)
                        .springClickable(shape = CircleShape) { onChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    FoodIcon(FoodBoxIcons.Close, size = 16.dp, tint = colors.inkFaint)
                }
            }
        }
    }
}

/** 单行输入：统一为淡墨底输入框，一眼可认出能打字 */
@Composable
fun LineField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    singleLine: Boolean = true,
    level: TypeLevel = TypeLevel.Body,
) {
    InputBox(
        value = value,
        onChange = onChange,
        placeholder = placeholder,
        modifier = modifier.padding(vertical = 6.dp),
        numeric = numeric,
        singleLine = singleLine,
        level = level,
    )
}

/** 44dp 触控区的线性图标按钮 */
@Composable
fun IconTap(
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    size: Dp = 20.dp,
    haptic: Haptic = Haptic.Light,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(44.dp)
            .springClickable(shape = CircleShape, haptic = haptic, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodIcon(icon, size = size, tint = if (enabled) tint else LocalFoodBoxColors.current.inkFaint)
    }
}

/**
 * 圆形勾选：空心墨色圆环 ↔ 墨色实底白勾；
 * 勾动效仿支付成功：实心圆淡入放大，白勾沿笔迹描出，再整颗轻弹。
 * 触控区 44dp。
 */
@Composable
fun CheckCircle(checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalFoodBoxColors.current
    val t by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = FoodBoxMotion.spatial(LocalMotionLevel.current),
        label = "checkT",
    )
    // 勾：延迟半拍描出（圆先出现，勾再画）
    val stroke by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 280, delayMillis = if (checked) 120 else 0,
            easing = FastOutSlowInEasing),
        label = "checkStroke",
    )
    // 轻弹：勾画完后整颗过冲一下
    val pop by animateFloatAsState(
        targetValue = if (checked) 1f else 1f,
        animationSpec = if (checked) spring(dampingRatio = 0.5f, stiffness = 600f)
        else spring(dampingRatio = 1f, stiffness = 800f),
        label = "checkPop",
    )
    val circle = 24.dp
    val progress = t.coerceIn(0f, 1f)
    Box(
        modifier
            .size(44.dp)
            .semantics {
                role = Role.Checkbox
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .springClickable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 实底淡入放大（未勾时 alpha 为 0）
        Box(
            Modifier.size(circle).clip(CircleShape)
                .graphicsLayer {
                    alpha = progress
                    scaleX = 0.6f + progress * 0.4f
                    scaleY = 0.6f + progress * 0.4f
                }
                .background(colors.indicator),
        )
        // 外圈圆环：未勾时墨色描边，勾时随进度缩为 0
        Box(
            Modifier.size(circle).graphicsLayer {
                val s = 1f - progress
                alpha = s
                scaleX = s
                scaleY = s
            }.border(1.dp, colors.inkFaint, CircleShape),
        )
        // 白勾：沿笔迹描出
        if (stroke > 0.01f) {
            Canvas(Modifier.size(circle).graphicsLayer {
                scaleX = pop; scaleY = pop
            }) {
                drawCheck(stroke.coerceIn(0f, 1f), colors.onIndicator)
            }
        }
    }
}

/** 三段折线的勾：短下笔 → 长上挑，按进度描出 */
private fun DrawScope.drawCheck(progress: Float, color: Color) {
    val w = size.width
    val h = size.height
    val p1 = Offset(w * 0.24f, h * 0.53f)
    val p2 = Offset(w * 0.44f, h * 0.72f)
    val p3 = Offset(w * 0.78f, h * 0.34f)
    val seg1 = 0.35f
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        if (progress <= seg1) {
            val f = progress / seg1
            lineTo(p1.x + (p2.x - p1.x) * f, p1.y + (p2.y - p1.y) * f)
        } else {
            lineTo(p2.x, p2.y)
            val f = (progress - seg1) / (1f - seg1)
            lineTo(p2.x + (p3.x - p2.x) * f, p2.y + (p3.y - p2.y) * f)
        }
    }
    drawPath(path, color, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** 页内默认取环境光；详情的壳级悬浮按钮取实际页面。 */
@Composable
fun BackCapsule(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalAmbientBackdrop.current,
    enabled: Boolean = true,
) {
    FrostedGlassSurface(
        modifier = modifier
            .statusBarsPadding()
            .padding(start = 24.dp, top = 8.dp)
            .size(44.dp)
            .semantics { contentDescription = "返回"; role = Role.Button }
            .springClickable(shape = CircleShape, enabled = enabled, onClick = onBack),
        shape = CircleShape,
        backdrop = backdrop,
        contentAlignment = Alignment.Center,
    ) {
        FoodIcon(FoodBoxIcons.Back, size = 20.dp)
    }
}

/**
 * 二级页骨架：返回胶囊 + 通铺列表，标题为列表首项的 Display。
 * [overlay] 画在列表之上，放底部悬浮条与页内弹层。
 */
@Composable
fun SubPage(
    title: String,
    onBack: () -> Unit,
    state: LazyListState = rememberLazyListState(),
    bottomExtra: Dp = 32.dp,
    subtitle: String = "",
    overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val colors = LocalFoodBoxColors.current
    Box(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            state = state,
            contentPadding = PaddingValues(start = PageGutter, end = PageGutter, top = top + PageTop, bottom = bottom + bottomExtra),
        ) {
            item(key = "page-title", contentType = "title") {
                FoodText(title, TypeLevel.Display)
                if (subtitle.isNotEmpty()) FoodText(subtitle, TypeLevel.Meta, color = colors.inkMuted)
                Spacer(Modifier.height(16.dp))
            }
            content()
        }
        TopFade()
        BackCapsule(onBack, Modifier.align(Alignment.TopStart))
        overlay()
    }
}

/** 缩略图（白名单：物理边界视觉块）；无图时用碗形占位 */
@Composable
fun Thumb(
    image: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    mark: String = "",
) {
    val colors = LocalFoodBoxColors.current
    Box(
        modifier
            .clip(RoundedCornerShape(corner))
            .background(if (image != null) colors.hairline else colors.hairline),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            if (mark.isNotEmpty()) FoodText(mark, TypeLevel.Title, color = colors.inkFaint) else FoodIcon(FoodBoxIcons.Bowl, size = 20.dp, tint = colors.inkFaint)
        }
    }
}
