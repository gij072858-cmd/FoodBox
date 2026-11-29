package com.gij072858.foodbox.feature.m3

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.MemberProfile
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.service.sichu.SichuVocabulary
import kotlinx.coroutines.delay

/** 可展开的选择行：标签 Body，当前值 Meta 淡墨单行；与 ActionRow、ToggleRow 同高同字阶 */
@Composable
fun ExpandableChoices(
    label: String,
    expanded: Boolean,
    toggle: () -> Unit,
    summary: String = "",
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motion = LocalMotionLevel.current
    val colors = LocalFoodBoxColors.current
    val turn by animateFloatAsState(if (expanded) 180f else 0f, FoodBoxMotion.spatial(motion), label = "chevron")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = RowHeight)
                .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                .springClickable(onClick = toggle),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoodText(label, TypeLevel.Body, maxLines = 1)
            Spacer(Modifier.width(12.dp))
            FoodText(summary, TypeLevel.Meta, Modifier.weight(1f), color = colors.inkMuted, maxLines = 1,
                align = androidx.compose.ui.text.style.TextAlign.End)
            Spacer(Modifier.width(4.dp))
            FoodIcon(FoodBoxIcons.ChevronDown, Modifier.rotate(turn), size = 18.dp, tint = colors.inkFaint)
        }
        trailing?.invoke()
    }
    AnimatedVisibility(expanded, enter = expandVertically(FoodBoxMotion.spatial(motion)),
        exit = shrinkVertically(FoodBoxMotion.spatial(motion))) {
        Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), content = content)
    }
}

@Composable
fun Options(label: String, values: List<Pair<String, String>>, selected: String, multiple: Boolean = false, change: (String) -> Unit) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    val chosen = if (multiple) SichuVocabulary.list(selected) else listOf(selected)
    val summary = values.filter { it.first in chosen }.joinToString("、") { it.second }
    ExpandableChoices(label, expanded, { expanded = !expanded }, summary.ifBlank { "未选" }) {
        values.forEach { (name, title) ->
            val on = name in chosen
            SelectionRow(title, on, if (multiple) Role.Checkbox else Role.RadioButton, onClick = {
                if (multiple) change((if (on) chosen - name else chosen + name).joinToString(","))
                else { change(name); expanded = false }
            })
        }
    }
}

@Composable
fun MemberRow(
    member: MemberProfile,
    onClick: () -> Unit,
    selected: Boolean? = null,
) {
    val role = if (member.isSelf) "本人" else when (member.role) {
        "kid" -> "儿童"
        "elder" -> "长辈"
        else -> "成人"
    }
    SelectionRow(
        member.name, selected, if (selected != null) Role.Checkbox else Role.Button,
        detail = role, height = if (selected == null) 56.dp else 48.dp, onClick = onClick,
    )
}

/** 展开后的选项行：未选淡墨、已选墨色加勾；单选与多选同一外观（020：选择框内用勾，不画圆圈） */
@Composable
private fun SelectionRow(
    label: String, on: Boolean?, type: Role, detail: String = "", height: Dp = 48.dp, onClick: () -> Unit,
) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = height).semantics {
            role = type
            if (on != null) {
                if (type == Role.Checkbox) toggleableState = if (on) ToggleableState.On else ToggleableState.Off
                else selected = on
            }
        }.springClickable(onClick = onClick).padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FoodText(label, TypeLevel.Body, Modifier.weight(1f), color = if (on == false) colors.inkMuted else colors.ink, maxLines = 1)
        if (detail.isNotBlank()) FoodText(detail, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (on == true) FoodIcon(FoodBoxIcons.Check, size = 18.dp)
            if (on == null) FoodIcon(FoodBoxIcons.Chevron, size = 16.dp, tint = colors.inkFaint)
        }
    }
}

@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Column(modifier, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        FoodText(value, if (center) TypeLevel.Headline else TypeLevel.Title)
        FoodText(label, TypeLevel.Meta, color = LocalFoodBoxColors.current.inkMuted)
    }
}

@Composable
fun ProgressLine(value: Float, color: Color = LocalFoodBoxColors.current.ink) {
    val motion = LocalMotionLevel.current
    val progress by animateFloatAsState(value.coerceIn(0f, 1f), FoodBoxMotion.spatial(motion), label = "metricProgress")
    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(color.copy(alpha = 0.12f))) {
        if (progress > 0) Box(Modifier.fillMaxWidth(progress.coerceIn(0.001f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable
fun Spinner() {
    val motion = LocalMotionLevel.current
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(motion) {
        if (motion != MotionLevel.Off) while (true) { phase = (phase + 12f) % 360f; delay(32) }
    }
    val ink = LocalFoodBoxColors.current.ink
    Canvas(Modifier.size(22.dp)) { drawArc(ink, phase, 100f, false, style = Stroke(2.dp.toPx())) }
}
