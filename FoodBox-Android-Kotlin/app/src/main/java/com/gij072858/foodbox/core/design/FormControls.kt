package com.gij072858.foodbox.core.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.domain.MotionLevel
import kotlin.math.abs

/*
 * 表单控件：一眼分清「输入」「选择」「单选分段」。
 * - InputBox：淡墨底圆角框 + 光标，聚焦时描边加深 —— 这里打字
 * - PickBox：同样的框，右侧下箭头 —— 点开浮窗选
 * - SlideSegment：玻璃滑块在选项间弹簧滑动 —— 几个里选一个
 * 标签一律放在控件上方（FormLabel）。
 */

/** 与卡内嵌套圆角一致（004：24 − 16 = 8） */
private val FieldShape = RoundedCornerShape(8.dp)

/** 输入框底色：极淡墨色，在页面与玻璃弹层上都能认出是可操作区域 */
@Composable
fun fieldFill(): Color {
    val c = LocalFoodBoxColors.current
    return c.ink.copy(alpha = if (c.isDark) 0.08f else 0.05f)
}

/**
 * 玻璃滑块材质：上亮下透的竖向渐变 + 上亮下暗的渐变亮边 + 极轻投影，
 * 透出底下的轨道与底色，不再是一块死白。
 */
@Composable
fun Modifier.glassPill(shape: Shape = CircleShape): Modifier {
    val c = LocalFoodBoxColors.current
    val fillTop = Color.White.copy(alpha = if (c.isDark) 0.22f else 0.80f)
    val fillBottom = Color.White.copy(alpha = if (c.isDark) 0.07f else 0.34f)
    val edgeTop = Color.White.copy(alpha = if (c.isDark) 0.38f else 0.95f)
    val edgeBottom = Color.White.copy(alpha = if (c.isDark) 0.05f else 0.22f)
    return this
        .shadow(2.dp, shape, clip = false, ambientColor = c.ink.copy(alpha = 0.10f), spotColor = c.ink.copy(alpha = 0.16f))
        .clip(shape)
        .background(Brush.verticalGradient(listOf(fillTop, fillBottom)))
        .border(0.75.dp, Brush.verticalGradient(listOf(edgeTop, edgeBottom)), shape)
}

/** 控件上方的标签；右侧可带一句极短提示（如「选填」「可多选」） */
@Composable
fun FormLabel(text: String, modifier: Modifier = Modifier, hint: String = "") {
    val colors = LocalFoodBoxColors.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        FoodText(text, TypeLevel.Meta, Modifier.weight(1f), color = colors.inkMuted, maxLines = 1)
        if (hint.isNotEmpty()) FoodText(hint, TypeLevel.Micro, color = colors.inkFaint, maxLines = 1)
    }
}

/** 控件之间的统一间距 */
@Composable
fun FormGap() = Spacer(Modifier.height(20.dp))

/** 文本输入框；点框内任意处都能聚焦 */
@Composable
fun InputBox(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    singleLine: Boolean = true,
    suffix: String = "",
    level: TypeLevel = TypeLevel.Body,
    onFocusChange: (Boolean) -> Unit = {},
    masked: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    /** 多行输入的最少行数 */
    minLines: Int = 3,
    requestFocus: Boolean = false,
) {
    val colors = LocalFoodBoxColors.current
    val type = LocalFoodBoxType.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(requestFocus) { if (requestFocus) focus.requestFocus() }
    LaunchedEffect(focused) { onFocusChange(focused) }
    val edge by animateColorAsState(
        if (focused) colors.ink.copy(alpha = 0.5f) else colors.hairline,
        spring(dampingRatio = 1f, stiffness = 600f),
        label = "fieldEdge",
    )
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(FieldShape)
            .background(fieldFill())
            .border(if (focused) 1.dp else 0.5.dp, edge, FieldShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
    ) {
        Box(Modifier.weight(1f), contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
            // 多行框聚焦即隐藏：中文输入法组字阶段不会与占位文字叠在一起
            if (value.isEmpty() && (singleLine || !focused)) FoodText(placeholder, level, color = colors.inkFaint, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
                singleLine = singleLine,
                minLines = if (singleLine) 1 else minLines,
                textStyle = type[level].copy(color = colors.ink),
                keyboardOptions = KeyboardOptions(keyboardType = when {
                    numeric -> KeyboardType.Decimal
                    masked -> KeyboardType.Password
                    else -> KeyboardType.Text
                }),
                visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None,
                interactionSource = interaction,
                cursorBrush = SolidColor(colors.ink),
            )
        }
        if (suffix.isNotEmpty()) {
            Spacer(Modifier.width(6.dp))
            FoodText(suffix, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        }
        trailing?.invoke()
    }
}

/** 选择框：与输入框同形，右侧下箭头；点开浮窗选择 */
@Composable
fun PickBox(value: String, placeholder: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalFoodBoxColors.current
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(FieldShape)
            .background(fieldFill())
            .border(0.5.dp, colors.hairline, FieldShape)
            .springClickable(shape = FieldShape, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodText(
            value.ifEmpty { placeholder },
            TypeLevel.Body,
            Modifier.weight(1f),
            color = if (value.isEmpty()) colors.inkFaint else colors.ink,
            maxLines = 1,
        )
        FoodIcon(FoodBoxIcons.ChevronDown, size = 18.dp, tint = colors.inkMuted)
    }
}

/** 步进框：− 数值 +，与输入框同形 */
@Composable
fun StepperBox(
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    minusEnabled: Boolean = true,
) {
    val colors = LocalFoodBoxColors.current
    Row(
        modifier
            .height(48.dp)
            .clip(FieldShape)
            .background(fieldFill())
            .border(0.5.dp, colors.hairline, FieldShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepKey("−", minusEnabled, onMinus)
        FoodText(value, TypeLevel.Title, Modifier.weight(1f), align = TextAlign.Center, maxLines = 1)
        StepKey("+", true, onPlus)
    }
}

/**
 * 数字框：宽度随内容自适应（最窄 64dp），数字居中，单位紧跟其后；
 * 位数变化时宽度以弹簧伸缩。与 44dp 的 − / + 等高。
 */
@Composable
fun NumberBox(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    unit: String = "",
    onFocusChange: (Boolean) -> Unit = {},
) {
    val colors = LocalFoodBoxColors.current
    val type = LocalFoodBoxType.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(focused) { onFocusChange(focused) }
    val edge by animateColorAsState(
        if (focused) colors.ink.copy(alpha = 0.5f) else colors.hairline,
        spring(dampingRatio = 1f, stiffness = 600f),
        label = "numberEdge",
    )
    val motion = LocalMotionLevel.current
    Row(
        modifier
            .height(44.dp)
            .widthIn(min = 64.dp)
            .animateContentSize(
                if (motion == MotionLevel.Off) {
                    androidx.compose.animation.core.snap()
                } else {
                    spring(dampingRatio = 0.8f, stiffness = 500f)
                },
            )
            .clip(FieldShape)
            .background(fieldFill())
            .border(if (focused) 1.dp else 0.5.dp, edge, FieldShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { focus.requestFocus() }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier
                .width(IntrinsicSize.Min)
                .widthIn(min = 12.dp)
                .focusRequester(focus),
            singleLine = true,
            textStyle = type[TypeLevel.Title].copy(color = colors.ink, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            interactionSource = interaction,
            cursorBrush = SolidColor(colors.ink),
        )
        if (unit.isNotEmpty()) {
            Spacer(Modifier.width(4.dp))
            FoodText(unit, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        }
    }
}

@Composable
private fun StepKey(glyph: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Box(
        Modifier
            .size(48.dp)
            .springClickable(shape = FieldShape, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodIcon(if (glyph == "+") FoodBoxIcons.Plus else FoodBoxIcons.Minus,
            size = 18.dp, tint = if (enabled) colors.ink else colors.inkFaint)
    }
}

/**
 * 单选分段：淡墨底轨道 + 玻璃滑块。切换时滑块按弹簧滑到新位置，全动效档按速度横向拉伸。
 * [selected] 为 -1 时不显示滑块。
 */
@Composable
fun SlideSegment(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val pos = remember { Animatable(selected.coerceAtLeast(0).toFloat()) }
    LaunchedEffect(selected, motion) {
        val target = selected.coerceAtLeast(0).toFloat()
        if (motion == MotionLevel.Off) {
            pos.snapTo(target)
        } else {
            pos.animateTo(target, spring(dampingRatio = 0.74f, stiffness = 420f))
        }
    }
    val stretch = motion == MotionLevel.Full
    Box(
        modifier
            .fillMaxWidth()
            .height((if (compact) 44.dp else 48.dp) * LocalDensity.current.fontScale.coerceIn(1f, 2f))
            .clip(CircleShape)
            .background(fieldFill())
            .padding(3.dp),
    ) {
        if (selected >= 0 && options.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(1f / options.size)
                    .graphicsLayer {
                        translationX = pos.value * size.width
                        val s = if (stretch) (abs(pos.velocity) * 0.03f).coerceIn(0f, 0.16f) else 0f
                        scaleX = 1f + s
                        scaleY = 1f - s * 0.2f
                    }
                    .glassPill(),
            )
        }
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                val fg by animateColorAsState(
                    if (on) colors.ink else colors.inkMuted,
                    spring(dampingRatio = 1f, stiffness = 600f),
                    label = "segFg",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics { this.selected = on }
                        .springClickable(shape = CircleShape) { if (!on) onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(label, style = LocalFoodBoxType.current.body.copy(
                        color = fg, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ), maxLines = 1)
                }
            }
        }
    }
}

/** 整行添加入口：细描边框 + 加号 + 短词 */
@Composable
fun AddRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalFoodBoxColors.current
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(FieldShape)
            .border(0.5.dp, colors.inkFaint, FieldShape)
            .springClickable(shape = FieldShape, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodIcon(FoodBoxIcons.Plus, size = 18.dp, tint = colors.ink)
        Spacer(Modifier.width(8.dp))
        FoodText(label, TypeLevel.Title, maxLines = 1)
    }
}

/** 次要操作按钮：淡墨底胶囊 */
@Composable
fun SoftButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val colors = LocalFoodBoxColors.current
    Box(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(fieldFill())
            .springClickable(shape = CircleShape, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodText(label, TypeLevel.Title, color = color.takeOrElse { colors.ink }, maxLines = 1)
    }
}

/**
 * 选项浮窗：标题 + 单选/多选提示 + 逐行列表（选中行墨色加勾）。
 * 单选点一下即关闭；多选底部有「完成」。[customPlaceholder] 非空时顶部可自填一个值。
 */
@Composable
fun ColumnScope.OptionSheet(
    title: String,
    options: List<String>,
    selected: Set<String>,
    multi: Boolean,
    onToggle: (String) -> Unit,
    onDone: () -> Unit,
    customPlaceholder: String = "",
) {
    val colors = LocalFoodBoxColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FoodText(title, TypeLevel.Title, Modifier.weight(1f))
        FoodText(if (multi) "可多选" else "选一个", TypeLevel.Meta, color = colors.inkFaint)
    }
    Spacer(Modifier.height(12.dp))
    if (customPlaceholder.isNotEmpty()) {
        var text by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            InputBox(text, { text = it }, customPlaceholder, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TextTap(
                "用这个",
                {
                    val t = text.trim()
                    if (t.isNotEmpty()) {
                        onToggle(t)
                        if (!multi) onDone()
                    }
                },
                enabled = text.isNotBlank(),
                color = if (text.isNotBlank()) colors.ink else colors.inkFaint,
            )
        }
        Spacer(Modifier.height(4.dp))
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        options.forEachIndexed { i, o ->
            val on = o in selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .springClickable {
                        onToggle(o)
                        if (!multi) onDone()
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FoodText(o, TypeLevel.Title, Modifier.weight(1f), color = if (on) colors.ink else colors.inkMuted, maxLines = 1)
                if (on) FoodIcon(FoodBoxIcons.Check, size = 18.dp, tint = colors.ink)
            }
            if (i < options.lastIndex) HairlineDivider()
        }
    }
    if (multi) {
        Spacer(Modifier.height(12.dp))
        SolidButton("完成", onDone)
    }
}
