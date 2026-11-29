package com.gij072858.foodbox.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** 玻璃卡外圆角 24、内边距 16；卡内控件按 004 取 24 − 16 = 8 */
val GlassPanelShape = RoundedCornerShape(24.dp)
val InnerShape = RoundedCornerShape(8.dp)

/**
 * 页内玻璃分组。[title] 非空时以 Headline 画在卡内顶部，[hint] 为标题右侧 Meta 淡墨短句。
 * 全部分组标题统一经此处，不在业务代码手写。
 */
@Composable
fun GlassSection(
    modifier: Modifier = Modifier,
    title: String = "",
    hint: String = "",
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    FrostedGlassSurface(
        modifier.fillMaxWidth(), shape = GlassPanelShape, backdrop = LocalAmbientBackdrop.current,
        shadow = false, edgeWidth = 0.25.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (title.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FoodText(title, TypeLevel.Headline, Modifier.weight(1f), maxLines = 1)
                    if (hint.isNotEmpty()) FoodText(hint, TypeLevel.Meta, color = LocalFoodBoxColors.current.inkMuted, maxLines = 1)
                    trailing?.invoke()
                }
            }
            content()
        }
    }
}

/** 多选分段：仅用于真正可多选、可全不选的集合（如季节）；单选一律用 [SlideSegment] */
@Composable
fun MultiSegment(options: List<String>, selected: Set<String>, onToggle: (String) -> Unit) {
    val colors = LocalFoodBoxColors.current
    val type = LocalFoodBoxType.current.body
    Row(
        Modifier.fillMaxWidth().clip(InnerShape).background(fieldFill()).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (label in options) {
            val on = label in selected
            Box(
                Modifier.weight(1f).heightIn(min = 40.dp)
                    .then(if (on) Modifier.glassPill(RoundedCornerShape(4.dp)) else Modifier)
                    .semantics {
                        role = Role.Checkbox
                        toggleableState = if (on) ToggleableState.On else ToggleableState.Off
                    }
                    .springClickable(shape = RoundedCornerShape(4.dp)) { onToggle(label) }
                    .padding(horizontal = 2.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(label, maxLines = 1, style = type.copy(
                    color = if (on) colors.ink else colors.inkMuted,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ))
            }
        }
    }
}
