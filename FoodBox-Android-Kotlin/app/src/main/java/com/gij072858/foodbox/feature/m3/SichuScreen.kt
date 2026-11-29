package com.gij072858.foodbox.feature.m3

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.data.secret.SecretKeyName
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.MemberProfile
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.service.matcher.MatchStatus
import com.gij072858.foodbox.core.service.sichu.SichuPlanner
import com.gij072858.foodbox.core.service.sichu.estimatedCaloriesPerPerson
import com.gij072858.foodbox.feature.shell.LocalToast
import com.gij072858.foodbox.feature.shell.ToastEvents

/** 生成按钮与悬浮导航之间、按钮自身所占的高度 */
private val ActionSize = 52.dp

@Composable
fun SichuScreen(vm: M3ViewModel, pantryOff: Boolean, open: (String) -> Unit, onSchedule: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val motion = LocalMotionLevel.current
    val configScroll = rememberLazyListState()
    val resultScroll = rememberLazyListState()
    val toast = LocalToast.current
    ToastEvents(vm.events)
    BackHandler(vm.result, onBack = vm::resetResult)
    LaunchedEffect(data.members, data.ready) {
        if (data.ready) vm.retainTableMembers(data.members)
    }
    val parameters = listOf(vm.meals, vm.selectedMembers, vm.dinerCount, vm.mode, vm.counts,
        vm.policy, vm.avoidRecent, vm.engine, pantryOff, data.body, data.members)
    LaunchedEffect(parameters) { if (data.ready) vm.parametersChanged(parameters) }
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 卡片进出与补位：整卡淡出、下方卡片弹簧上移
    val place = if (motion == MotionLevel.Off) null else spring<IntOffset>(dampingRatio = 0.86f, stiffness = 380f)
    val fade = if (motion == MotionLevel.Off) null else spring<Float>(dampingRatio = 1f, stiffness = 500f)
    AnimatedContent(
        vm.result, transitionSpec = {
            FoodBoxMotion.tabEnter(motion, targetState) togetherWith FoodBoxMotion.tabExit(motion, targetState)
        }, label = "sichuResult",
    ) { result ->
        // 配置页按钮浮在悬浮导航之上；结果页导航隐藏，按钮贴底
        val clearance = if (result) 24.dp else NavClearance - 16.dp
        val scroll = if (result) resultScroll else configScroll
        Box(Modifier.fillMaxSize()) {
            // 与仓库、菜式、掌序一致：内容通铺到底，从悬浮层下方滑过，不截断、不加底部渐隐
            LazyColumn(
                Modifier.fillMaxSize(),
                state = scroll,
                contentPadding = PaddingValues(PageGutter, top + PageTop, PageGutter, bottom + clearance + ActionSize + 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item("title") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        FoodText(if (result) "配餐结果" else "私厨", TypeLevel.Display, Modifier.weight(1f))
                        if (result) IconTap(M3Icons.Refresh, { vm.generate(pantryOff, true) },
                            Modifier.semantics { contentDescription = "换一批" }, enabled = !vm.busy)
                    }
                }
                if (result) {
                    vm.plan?.meals?.forEachIndexed { mealIndex, meal ->
                        item("meal:$mealIndex") {
                            val calories = meal.estimatedCaloriesPerPerson()
                            GlassSection(title = meal.title, hint = calories?.let { "约 $it kcal / 人" } ?: "— kcal / 人") {
                                meal.dishes.forEachIndexed { dishIndex, dish ->
                                    if (dishIndex > 0) HairlineDivider()
                                    AnimatedContent(
                                        dish, transitionSpec = {
                                            FoodBoxMotion.tabEnter(motion, true) togetherWith FoodBoxMotion.tabExit(motion, true)
                                        }, label = "replaceDish",
                                    ) { shown ->
                                        Row(Modifier.fillMaxWidth().heightIn(min = RowHeight).padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            val colors = LocalFoodBoxColors.current
                                            Column(Modifier.weight(1f)) {
                                                FoodText(shown.name, TypeLevel.Title, maxLines = 1)
                                                val stock = remember(shown.recipeId, data.items, data.recipes, pantryOff) {
                                                    if (pantryOff) null else data.recipes.firstOrNull { it.id == shown.recipeId }
                                                        ?.let { vm.app.matcher.match(it, data.items) }
                                                }
                                                val metadata = buildList {
                                                    add(SichuPlanner.slotLabel(shown.slot))
                                                    add("${shown.durationMinutes} 分钟")
                                                    if (shown.recipeId == 0L) add("草案")
                                                    if (stock != null) add(if (stock.status == MatchStatus.CanCook)
                                                        "食材齐备" else "缺 ${stock.missing.size} 样")
                                                }.joinToString(" · ")
                                                FoodText(metadata, TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
                                                if (shown.serveNote.isNotBlank()) FoodText(shown.serveNote, TypeLevel.Meta,
                                                    color = colors.inkMuted, maxLines = 2)
                                            }
                                            val locked = (mealIndex to dishIndex) in vm.locks
                                            IconTap(if (locked) M3Icons.Lock else M3Icons.Unlock,
                                                { vm.toggleLock(mealIndex, dishIndex) },
                                                Modifier.semantics {
                                                    contentDescription = if (locked) "解锁${shown.name}" else "锁定${shown.name}"
                                                    stateDescription = if (locked) "已锁定" else "未锁定"
                                                }, enabled = !vm.busy)
                                            IconTap(M3Icons.Refresh, { vm.replace(mealIndex, dishIndex) },
                                                Modifier.semantics { contentDescription = "重抽${shown.name}" },
                                                enabled = !locked && !vm.busy)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item("meals") { SichuMeals(vm, Modifier.animateItem(fade, place, fade)) }
                    // 一人食：同桌整卡退场，食客改在配餐卡里选
                    if (vm.mode != 1) item("table") { SichuTable(vm, data, open, Modifier.animateItem(fade, place, fade)) }
                    item("strategy") { SichuStrategy(vm, data, pantryOff, open, Modifier.animateItem(fade, place, fade)) }
                    item("body") {
                        GlassSection(Modifier.animateItem(fade, place, fade)) { ActionRow("身体档案") { open("body") } }
                    }
                }
            }
            TopFade()
            if (result) BackCapsule(vm::resetResult)
            Column(Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
                .padding(end = PageGutter, bottom = clearance), horizontalAlignment = Alignment.CenterHorizontally) {
                if (vm.busy) {
                    LiquidGlassSurface(
                        Modifier.size(ActionSize).semantics { contentDescription = "取消" }
                            .springClickable(shape = CircleShape, onClick = vm::cancel),
                        backdrop = LocalAmbientBackdrop.current,
                    ) { Spinner() }
                } else {
                    GlassCircle(
                        if (result) FoodBoxIcons.Queue else FoodBoxIcons.Spark,
                        {
                            if (result) vm.push { feedback ->
                                toast.show(feedback)
                                vm.result = false
                                onSchedule()
                            } else vm.generate(pantryOff)
                        },
                        label = if (result) "加入掌序" else "生成配餐",
                        enabled = data.ready && vm.meals.isNotEmpty(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SichuStrategy(vm: M3ViewModel, data: M3Data, pantryOff: Boolean, open: (String) -> Unit, modifier: Modifier) {
    val motion = LocalMotionLevel.current
    GlassSection(modifier, title = "配餐") {
        SlideSegment(listOf("智能配比", "一人食", "自由指定"), vm.mode, vm::selectMode)
        // 一人食：在模式下方弹出食客选择
        AnimatedVisibility(vm.mode == 1 && data.members.isNotEmpty(),
            enter = expandVertically(FoodBoxMotion.spatial(motion)) + fadeIn(FoodBoxMotion.alphaSpec(motion)),
            exit = shrinkVertically(FoodBoxMotion.spatial(motion)) + fadeOut(FoodBoxMotion.alphaSpec(motion))) {
            SoloPicker(data.members, vm.selectedMembers, vm::selectSolo)
        }
        AnimatedVisibility(vm.mode == 2,
            enter = expandVertically(FoodBoxMotion.spatial(motion)) + fadeIn(FoodBoxMotion.alphaSpec(motion)),
            exit = shrinkVertically(FoodBoxMotion.spatial(motion)) + fadeOut(FoodBoxMotion.alphaSpec(motion))) {
            NumberWheels(
                WheelColumn("荤", vm.counts.mains, 0..5) { vm.counts = vm.counts.copy(mains = it) },
                WheelColumn("素", vm.counts.vegs, 0..5) { vm.counts = vm.counts.copy(vegs = it) },
                WheelColumn("汤", vm.counts.soups, 0..3) { vm.counts = vm.counts.copy(soups = it) },
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        if (!pantryOff) ChoiceRow("库存策略", listOf("严守", "临期优先", "允许微缺"), vm.policy) { vm.policy = it }
        ToggleRow("避开近 3 天", vm.avoidRecent) { vm.avoidRecent = it }
        HairlineDivider()
        ToggleRow("AI 配餐", vm.engine) { enabled ->
            vm.action {
                if (enabled && vm.app.secrets.get(SecretKeyName.DeepSeekApiKey).isNullOrBlank()) open("ai")
                else vm.engine = enabled
            }
        }
    }
}

/**
 * 一人食的食客：本人排第一，没选别人即为本人。
 * 五人以内分段一下即选；更多时收成展开行，避免分段挤成一排细字。
 */
@Composable
private fun SoloPicker(members: List<MemberProfile>, selected: Set<Long>, select: (Long?) -> Unit) {
    val ordered = remember(members) { members.sortedByDescending { it.isSelf } }
    val current = ordered.indexOfFirst { it.id in selected }.takeIf { it >= 0 }
        ?: ordered.indexOfFirst { it.isSelf }.coerceAtLeast(0)
    fun pick(i: Int) { ordered.getOrNull(i)?.let { select(if (it.isSelf) null else it.id) } }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        when {
            // 只有本人一个食客：小胶囊即可，不占满整行
            ordered.size <= 1 -> {
                FormLabel("食客")
                SoloChip()
            }
            ordered.size <= 5 -> {
                FormLabel("食客")
                SlideSegment(ordered.map { if (it.isSelf) "本人" else it.name }, current, ::pick, compact = true)
            }
            else -> {
                var expanded by rememberSaveable { mutableStateOf(false) }
                ExpandableChoices("食客", expanded, { expanded = !expanded },
                    ordered.getOrNull(current)?.let { if (it.isSelf) "本人" else it.name }.orEmpty()) {
                    ordered.forEachIndexed { i, m ->
                        MemberRow(m, selected = i == current, onClick = { pick(i); expanded = false })
                    }
                }
            }
        }
    }
}

/** 唯一食客「本人」：左对齐玻璃胶囊 */
@Composable
private fun SoloChip() {
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .glassPill(CircleShape)
            .semantics { this.selected = true }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        FoodText("本人", TypeLevel.Body, maxLines = 1)
    }
}
