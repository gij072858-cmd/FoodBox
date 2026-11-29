package com.gij072858.foodbox.feature.m3

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import kotlinx.coroutines.launch

@Composable
internal fun SichuMeals(vm: M3ViewModel, modifier: Modifier) {
    val summary = mealSummary(vm.meals)
    val motion = LocalMotionLevel.current
    GlassSection(modifier, title = "餐段", trailing = {
        AnimatedContent(summary, transitionSpec = {
            fadeIn(FoodBoxMotion.alphaSpec(motion)) togetherWith fadeOut(FoodBoxMotion.alphaSpec(motion))
        }, label = "mealSummary") { label ->
            FoodText(label, TypeLevel.Meta, color = LocalFoodBoxColors.current.inkMuted, maxLines = 1)
        }
    }) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScheduleMeals.planned.forEach { meal ->
                TableChoicePill(meal, meal in vm.meals, { vm.toggleMeal(meal) }, Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SichuTable(vm: M3ViewModel, data: M3Data, open: (String) -> Unit, modifier: Modifier) {
    val colors = LocalFoodBoxColors.current
    val table = vm.table
    val manage = { open("members") }
    val members = remember(data.members) { data.members.withSelf() }
    GlassSection(modifier, title = "同桌", trailing = {
        AnimatedDinerCount(table.total, TypeLevel.Meta, colors.inkMuted) { "共 $it 人" }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.heightIn(min = 36.dp).springClickable(shape = CircleShape, onClick = manage)
                .padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoodText("管理", TypeLevel.Meta, color = colors.ink, maxLines = 1)
            FoodIcon(FoodBoxIcons.Chevron, size = 15.dp, tint = colors.inkMuted)
        }
    }) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            members.forEach { member ->
                val id = if (member.isSelf) SelfDinerId else member.id
                key(id) {
                    TableChoicePill(if (member.isSelf) "本人" else member.name, id in table.memberIds, { vm.toggleMember(id) })
                }
            }
            FrostedGlassSurface(
                Modifier.size(44.dp, 40.dp).semantics { contentDescription = "添加同桌成员" }
                    .springClickable(shape = CircleShape, onClick = manage),
                shape = CircleShape, backdrop = LocalAmbientBackdrop.current, shadow = false,
                contentAlignment = Alignment.Center,
            ) {
                FoodIcon(FoodBoxIcons.Plus, tint = colors.inkMuted, size = 18.dp)
            }
        }
        HairlineDivider(Modifier.padding(vertical = 14.dp), HairlineStyle.Solid)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FoodText("临时客", TypeLevel.Body, Modifier.weight(1f))
            GuestStepper(table, vm::stepGuest)
        }
    }
}

@Composable
private fun TableChoicePill(label: String, selected: Boolean, toggle: () -> Boolean, modifier: Modifier = Modifier) {
    val motion = LocalMotionLevel.current
    val colors = LocalFoodBoxColors.current
    val backdrop = LocalAmbientBackdrop.current
    val blend = animateFloatAsState(if (selected) 1f else 0f, FoodBoxMotion.alphaSpec(motion), label = "choiceGlass")
    val showFrosted by remember { derivedStateOf { blend.value < 0.999f } }
    val showLiquid by remember { derivedStateOf { blend.value > 0.001f } }
    val ink by animateColorAsState(
        if (selected) LightColors.ink else colors.inkMuted,
        FoodBoxMotion.spatial(motion), label = "choiceInk",
    )
    val (nudge, reject) = rememberRejection()
    Box(
        modifier.heightIn(min = 40.dp)
            .graphicsLayer { translationX = nudge.value.dp.toPx() }
            .semantics {
                role = Role.Checkbox
                toggleableState = if (selected) ToggleableState.On else ToggleableState.Off
            }
            .springClickable(shape = CircleShape) { if (!toggle()) reject() },
        contentAlignment = Alignment.Center,
    ) {
        if (showFrosted) {
            FrostedGlassSurface(Modifier.matchParentSize(), shape = CircleShape, backdrop = backdrop, shadow = false) {}
        }
        if (showLiquid) {
            LiquidGlassSurface(
                Modifier.matchParentSize().graphicsLayer { alpha = blend.value },
                backdrop = backdrop, tint = Color.White.copy(alpha = 0.88f), effectScale = 0.5f,
            ) {}
        }
        FoodText(label, TypeLevel.Body, Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            color = ink, maxLines = 1, weight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
private fun GuestStepper(table: TableSelection, step: (Int) -> Boolean) {
    val colors = LocalFoodBoxColors.current
    val (nudge, reject) = rememberRejection()
    FrostedGlassSurface(
        Modifier.width(108.dp).heightIn(min = 34.dp).graphicsLayer { translationX = nudge.value.dp.toPx() },
        shape = CircleShape, backdrop = LocalAmbientBackdrop.current, shadow = false,
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.width(108.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(FoodBoxIcons.Minus, { if (!step(-1)) reject() },
                Modifier.size(36.dp, 34.dp).semantics { contentDescription = "减少临时客" },
                size = 16.dp, enabled = table.guests > 0)
            Box(Modifier.width(0.5.dp).height(14.dp).background(colors.hairline))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                AnimatedDinerCount(table.guests, TypeLevel.Meta, colors.ink) { it.toString() }
            }
            Box(Modifier.width(0.5.dp).height(14.dp).background(colors.hairline))
            IconTap(FoodBoxIcons.Plus, { if (!step(1)) reject() },
                Modifier.size(36.dp, 34.dp).semantics { contentDescription = "增加临时客" },
                size = 16.dp, enabled = table.total < MaxDiners)
        }
    }
}

@Composable
private fun AnimatedDinerCount(count: Int, level: TypeLevel, color: Color, text: (Int) -> String) {
    val motion = LocalMotionLevel.current
    AnimatedContent(count, Modifier.clipToBounds(), transitionSpec = {
        if (motion == MotionLevel.Off) {
            EnterTransition.None togetherWith ExitTransition.None
        } else {
            val direction = if (targetState > initialState) 1 else -1
            (slideInVertically(FoodBoxMotion.offsetSpec(motion)) { it / 3 * direction } +
                fadeIn(FoodBoxMotion.alphaSpec(motion))) togetherWith
                (slideOutVertically(FoodBoxMotion.offsetSpec(motion)) { -it / 3 * direction } +
                    fadeOut(FoodBoxMotion.alphaSpec(motion)))
        }
    }, label = "dinerCount") { value ->
        FoodText(text(value), level, color = color, maxLines = 1)
    }
}

@Composable
private fun rememberRejection(): Pair<Animatable<Float, AnimationVector1D>, () -> Unit> {
    val motion = LocalMotionLevel.current
    val scope = rememberCoroutineScope()
    val offset = remember(motion) { Animatable(0f) }
    return offset to {
        if (motion != MotionLevel.Off) scope.launch {
            offset.snapTo(if (motion == MotionLevel.Full) -4f else -2f)
            offset.animateTo(0f, FoodBoxMotion.spatial(motion))
        }
    }
}
