package com.gij072858.foodbox.feature.schedule

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.PrepLine
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.ScheduleItem
import com.gij072858.foodbox.core.domain.amountText
import com.gij072858.foodbox.core.service.matcher.MatchStatus
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import com.gij072858.foodbox.core.service.schedule.SchedulePlanner
import com.gij072858.foodbox.core.service.schedule.SessionClock
import com.gij072858.foodbox.feature.shell.ConfirmRequest
import com.gij072858.foodbox.feature.shell.LocalOverlay
import com.gij072858.foodbox.feature.shell.LocalToast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SchedulePanel(val segment: Int, val meal: ScheduleMealState?, val mealIndex: Int)

@Composable
fun ScheduleScreen(
    controller: ScheduleController,
    onRun: () -> Unit,
    onShopping: () -> Unit,
    initialSegment: Int = 0,
    onBack: (() -> Unit)? = null,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val motion = LocalMotionLevel.current
    val toast = LocalToast.current
    val colors = LocalFoodBoxColors.current
    val overlay = LocalOverlay.current
    val scope = rememberCoroutineScope()
    var segment by rememberSaveable { mutableIntStateOf(initialSegment.coerceIn(0, 1)) }
    var preferredMeal by rememberSaveable { mutableStateOf<String?>(null) }
    val selection = state.meals.firstOrNull { it.meal == preferredMeal }
        ?: state.meals.firstOrNull { it.meal == state.session?.meal }
        ?: state.meals.firstOrNull()
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.session?.startedAtMs) {
        if (preferredMeal == null) preferredMeal = state.session?.meal
        while (state.session != null) { now = System.currentTimeMillis(); delay(1000) }
    }
    LaunchedEffect(state.message) {
        if (state.message.isNotEmpty()) { toast.show(state.message); controller.clearMessage() }
    }
    fun start(meal: String) {
        scope.launch { if (controller.startOrResume(meal)) onRun() }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = top + PageTop)) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = PageGutter),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column {
                    FoodText("掌序", TypeLevel.Display)
                    Spacer(Modifier.height(12.dp))
                    SlideSegment(listOf("队列", "备料"), segment, { segment = it }, compact = true)
                }
                state.session?.let { session ->
                    GlassSection(Modifier.springClickable { start(session.meal) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                FoodText("${ScheduleMeals.title(session.meal)}烹饪中", TypeLevel.Title)
                                FoodText(SessionClock.clockText(session.elapsedSeconds(now)), TypeLevel.Meta, color = colors.inkMuted)
                            }
                            // 播放键只做暂停 / 继续，不进详情
                            IconTap(if (session.paused) FoodBoxIcons.Play else FoodBoxIcons.Pause,
                                { controller.togglePause() },
                                Modifier.semantics {
                                    contentDescription = if (session.paused) "继续" else "暂停"
                                })
                            IconTap(FoodBoxIcons.Trash, {
                                overlay.ask(ConfirmRequest("放弃本次烹饪？", "放弃", true, onConfirm = { controller.abandon(session) }))
                            }, Modifier.semantics { contentDescription = "放弃本次烹饪" })
                        }
                    }
                }
                if (state.meals.size > 1) {
                    TextTabs(
                        state.meals.map { ScheduleMeals.title(it.meal) },
                        state.meals.indexOf(selection), { preferredMeal = state.meals[it].meal }, compact = true,
                    )
                }
            }
            AnimatedContent(
                targetState = SchedulePanel(segment, selection, state.meals.indexOf(selection)),
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                contentKey = { it.segment to it.meal?.meal },
                transitionSpec = {
                    val forward = if (targetState.segment != initialState.segment) {
                        targetState.segment > initialState.segment
                    } else {
                        targetState.mealIndex > initialState.mealIndex
                    }
                    FoodBoxMotion.tabSlide(motion, forward)
                },
                label = "schedulePanel",
            ) { panel ->
                val meal = panel.meal
                val queue = panel.segment == 0
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(PageGutter, 12.dp, PageGutter, nav + if (onBack == null) NavClearance else 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (meal == null) {
                        item("empty") { EmptySchedule(panel.segment) }
                        return@LazyColumn
                    }
                    item("meal") {
                        GlassSection {
                            val title = ScheduleMeals.title(meal.meal)
                            if (queue) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        FoodText(title, TypeLevel.Title)
                                        FoodText("${meal.rows.size} 道 · 约 ${meal.timeline.totalMinutes} 分钟", TypeLevel.Meta,
                                            color = colors.inkMuted)
                                    }
                                    // 开火：直接开始这一餐；烹饪中时由上方会话卡继续
                                    if (state.session == null) IconTap(FoodBoxIcons.Flame, { start(meal.meal) },
                                        Modifier.semantics { contentDescription = "开火$title" },
                                        size = 22.dp, haptic = Haptic.Strong,
                                        enabled = meal.timeline.steps.isNotEmpty())
                                }
                            } else {
                                val ready = meal.prep.count { controller.isChecked(meal.meal, it.name, it.unit, state.checked) }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        FoodText("$title · 备料", TypeLevel.Title)
                                        val progress = if (meal.prep.isEmpty()) "还没有备料" else "已备 $ready / ${meal.prep.size} 样"
                                        FoodText(progress, TypeLevel.Meta, color = colors.inkMuted)
                                    }
                                    if (!state.pantryOff) IconTap(FoodBoxIcons.Cart, onShopping,
                                        Modifier.semantics { contentDescription = "查看待买清单" })
                                }
                                if (meal.prep.isNotEmpty()) {
                                    val progress by animateFloatAsState(
                                        ready.toFloat() / meal.prep.size, FoodBoxMotion.spatial(motion), label = "prep",
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(colors.hairline)) {
                                        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(colors.ink))
                                    }
                                }
                            }
                        }
                    }
                    if (queue) {
                        items(meal.rows, key = { "q:${it.id}" }) { row ->
                            Box(Modifier.animateItem()) {
                                state.recipes[row.recipeId]?.let { QueueRow(row, it, state, controller) }
                            }
                        }
                    } else {
                        SchedulePlanner.groupPrep(meal.prep).forEach { group ->
                            item("prep:${group.group}") {
                                FoodText(group.title, TypeLevel.Title, Modifier.animateItem().padding(top = 10.dp))
                            }
                            items(group.lines, key = { "${group.group}:${it.name}:${it.unit}" }) { line ->
                                val checked = controller.isChecked(meal.meal, line.name, line.unit, state.checked)
                                Box(Modifier.animateItem()) {
                                    PrepRow(line, checked) { controller.toggleChecked(meal.meal, line.name, line.unit) }
                                }
                            }
                        }
                    }
                }
            }
        }
        TopFade()
        if (onBack != null) BackCapsule(onBack)
    }
}

@Composable
private fun QueueRow(row: ScheduleItem, recipe: Recipe, state: ScheduleUiState, controller: ScheduleController) {
    val colors = LocalFoodBoxColors.current
    val overlay = LocalOverlay.current
    val canCook = remember(recipe, state.items) { controller.match(recipe) == MatchStatus.CanCook }
    val image = remember(recipe) { controller.imageFor(recipe) }
    val active = state.session?.let { it.meal == row.meal && row.recipeId in it.recipeIds } == true
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).semantics {
            contentDescription = "${recipe.name}，${row.servings} 份"
        }.springClickable(enabled = !active) { overlay.showSheet { DishOptions(row, recipe, controller) } },
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(image, Modifier.size(64.dp), corner = 16.dp)
        Column(Modifier.weight(1f)) {
            FoodText(recipe.name, TypeLevel.Title, maxLines = 2)
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!state.pantryOff && canCook) {
                    FoodIcon(FoodBoxIcons.Check, Modifier.semantics { contentDescription = "食材齐全" }, size = 16.dp, tint = colors.ok)
                    Spacer(Modifier.width(6.dp))
                }
                FoodText(recipe.durationText, TypeLevel.Meta, color = colors.inkMuted)
            }
        }
        FoodText("${row.servings} 份", TypeLevel.Meta, color = colors.inkMuted)
    }
}

@Composable
private fun DishOptions(row: ScheduleItem, recipe: Recipe, controller: ScheduleController) {
    val overlay = LocalOverlay.current
    val colors = LocalFoodBoxColors.current
    var servings by remember(row.id) { mutableIntStateOf(row.servings) }
    Column(Modifier.fillMaxWidth().imePadding()) {
        FoodText(recipe.name, TypeLevel.Title)
        Spacer(Modifier.height(12.dp))
        NumberWheel("份数", servings, 1..maxOf(30, servings), { servings = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassCircle(FoodBoxIcons.Trash, { controller.remove(row.recipeId); overlay.hideSheet() },
                tint = colors.danger, label = "移出待做")
            GlassCircle(FoodBoxIcons.Check, { controller.setServings(row.recipeId, servings); overlay.hideSheet() }, label = "保存份数")
        }
    }
}

@Composable
private fun PrepRow(line: PrepLine, checked: Boolean, onToggle: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).semantics(mergeDescendants = true) {
            role = Role.Checkbox
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        }.springClickable(onClick = onToggle),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (checked) FoodIcon(FoodBoxIcons.Check, size = 18.dp)
        }
        BasicText(line.name.forDisplay(), Modifier.weight(1f), style = LocalFoodBoxType.current.body.copy(
            color = if (checked) colors.inkMuted else colors.ink,
            textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
        ))
        FoodText(if (line.needed > 0) amountText(line.needed, line.unit) else "适量", TypeLevel.Meta, color = colors.inkMuted)
    }
}

@Composable
private fun EmptySchedule(segment: Int) {
    val colors = LocalFoodBoxColors.current
    Column(Modifier.fillMaxWidth().padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FoodIcon(if (segment == 0) FoodBoxIcons.Bowl else FoodBoxIcons.Checklist, size = 38.dp, tint = colors.inkMuted)
        Spacer(Modifier.height(14.dp))
        FoodText(if (segment == 0) "掌序是空的" else "还没有备料", TypeLevel.Title)
        Spacer(Modifier.height(6.dp))
        FoodText("从菜式或私厨加入", TypeLevel.Body, color = colors.inkMuted)
    }
}
