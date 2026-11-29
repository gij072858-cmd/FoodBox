package com.gij072858.foodbox.feature.schedule

import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.data.db.dao.SettleStatus
import com.gij072858.foodbox.core.domain.HangSnapshot
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.PrepLine
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.RunSession
import com.gij072858.foodbox.core.domain.ScheduleItem
import com.gij072858.foodbox.core.domain.SettlePreview
import com.gij072858.foodbox.core.domain.Timeline
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import com.gij072858.foodbox.core.service.schedule.SchedulePlanner
import com.gij072858.foodbox.core.service.schedule.SessionClock
import com.gij072858.foodbox.core.service.matcher.MatchStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

data class ScheduleUiState(
    val queue: List<ScheduleItem> = emptyList(),
    val recipes: Map<Long, Recipe> = emptyMap(),
    val items: List<Item> = emptyList(),
    val meals: List<ScheduleMealState> = emptyList(),
    val stoveCount: Int = 2,
    val session: RunSession? = null,
    val checked: Set<String> = emptySet(),
    val pantryOff: Boolean = false,
    val soundMuted: Boolean = false,
    val preview: SettlePreview? = null,
    val message: String = "",
)

data class ScheduleMealState(
    val meal: String,
    val rows: List<ScheduleItem>,
    val timeline: Timeline,
    val prep: List<PrepLine>,
)

private data class ScheduleSource(
    val queue: List<ScheduleItem>,
    val recipes: List<Recipe>,
    val items: List<Item>,
    val session: RunSession?,
)

private data class ScheduleControls(
    val stoves: Int,
    val pantryOff: Boolean,
    val checked: Set<String>,
    val soundMuted: Boolean,
)

/** Shared by queue, preparation and the immersive run route. */
class ScheduleController(private val app: FoodBoxApp) {
    private val repo = app.repository
    private val stoves = MutableStateFlow(2)
    private val pantryOff = MutableStateFlow(false)
    private val checked = MutableStateFlow<Set<String>>(emptySet())
    private val soundMuted = MutableStateFlow(false)
    private val _state = MutableStateFlow(ScheduleUiState())
    val state: StateFlow<ScheduleUiState> = _state

    init {
        app.appScope.launch { app.m3.user.collect { stoves.value = SchedulePlanner.clampStoves(it.stoveCount) } }
        app.appScope.launch {
            checked.value = repo.metaGetJson(CHECKED_KEY, ListSerializer(String.serializer()))?.toSet().orEmpty()
            soundMuted.value = repo.metaGet("schedule_sound_muted") == "true"
        }
        app.appScope.launch {
            val source = combine(repo.observeSchedule(), repo.observeRecipesFull(), repo.observeItems(),
                repo.observeRunSession()) { queue, recipes, items, session ->
                ScheduleSource(queue, recipes, items, session)
            }
            val controls = combine(stoves, pantryOff, checked, soundMuted) { count, off, ready, muted ->
                ScheduleControls(count, off, ready, muted)
            }
            combine(source, controls) { input, control ->
                val recipes = input.recipes.associateBy { it.id }
                val meals = ScheduleMeals.group(input.queue).map { (meal, rows) ->
                    val dishes = rows.mapNotNull { recipes[it.recipeId] }
                    val portions = rows.associate { it.recipeId to it.servings }
                    ScheduleMealState(
                        meal, rows, SchedulePlanner.buildTimeline(dishes, portions, control.stoves),
                        SchedulePlanner.buildPrep(
                            SchedulePlanner.scaleIngredients(dishes, portions),
                            if (control.pantryOff) emptyList() else input.items, app.matcher,
                        ),
                    )
                }
                ScheduleUiState(input.queue, recipes, input.items, meals, control.stoves,
                    input.session, control.checked, control.pantryOff, control.soundMuted)
            }.collect { next ->
                _state.update { previous -> next.copy(preview = previous.preview, message = previous.message) }
            }
        }
    }

    fun setPantryOff(value: Boolean) { pantryOff.value = value }
    fun clearMessage() { _state.update { it.copy(message = "") } }
    private fun message(value: String) { _state.update { it.copy(message = value) } }

    fun setServings(recipeId: Long, servings: Int) = app.appScope.launch {
        repo.setScheduleServings(recipeId, servings)
    }

    fun remove(recipeId: Long) = app.appScope.launch { repo.removeScheduleItem(recipeId) }

    fun setStoves(count: Int) = app.appScope.launch {
        val chosen = SchedulePlanner.clampStoves(count)
        stoves.value = chosen
        repo.setStoveCount(chosen)
    }

    fun toggleChecked(meal: String, name: String, unit: String) = app.appScope.launch {
        val key = prepKey(meal, name, unit)
        checked.update { if (key in it) it - key else it + key }
        repo.metaSetJson(CHECKED_KEY, ListSerializer(String.serializer()), checked.value.sorted())
    }

    fun isChecked(meal: String, name: String, unit: String, checked: Set<String>) =
        prepKey(meal, name, unit) in checked

    private fun prepKey(meal: String, name: String, unit: String): String {
        return "$meal\u001f${app.matcher.canonical(name)}\u001f$unit"
    }

    fun match(recipe: Recipe): MatchStatus = app.matcher.match(recipe, state.value.items).status

    fun imageFor(recipe: Recipe): String? =
        com.gij072858.foodbox.feature.recipes.RecipesViewModel.dishImage(app.images, recipe)

    fun toggleSound() = app.appScope.launch {
        soundMuted.value = !soundMuted.value
        repo.metaSet("schedule_sound_muted", soundMuted.value.toString())
    }

    fun nutrition(session: RunSession): Triple<Double, Double, Double> {
        val recipes = session.recipeIds.mapNotNull { state.value.recipes[it] }
        val totals = recipes.map { recipe ->
            val servings = session.servings[recipe.id] ?: recipe.baseServings.coerceAtLeast(1)
            val n = app.nutrition.recipe(recipe)
            Triple(n.kcal * servings, n.proteinG * servings, n.carbG * servings)
        }
        return Triple(totals.sumOf { it.first }, totals.sumOf { it.second }, totals.sumOf { it.third })
    }

    suspend fun startOrResume(meal: String): Boolean {
        val snapshot = state.value
        val session = repo.transaction {
            val active = repo.loadRunSession()
            when {
                active != null && active.meal != meal -> {
                    message("${ScheduleMeals.title(active.meal)}正在烹饪")
                    null
                }
                active != null -> active
                else -> {
                    val started = ScheduleMeals.start(
                        meal, repo.scheduleItems(), snapshot.recipes, snapshot.stoveCount,
                        System.currentTimeMillis(),
                    )
                    if (started == null) message("这餐还没有步骤")
                    else repo.saveRunSession(started)
                    started
                }
            }
        } ?: return false
        TimerAlarms.sync(app, session)
        CookingForegroundService.start(app)
        return true
    }

    fun abandon(expected: RunSession) = app.appScope.launch {
        val abandoned = repo.transaction {
            val active = repo.loadRunSession()
            if (active == null || active.startedAtMs != expected.startedAtMs || active.meal != expected.meal) {
                return@transaction null
            }
            repo.saveRunSession(null)
            active
        } ?: return@launch
        TimerAlarms.cancelAll(app, abandoned)
        CookingForegroundService.stop(app)
        _state.update { it.copy(preview = null) }
    }

    fun stepTo(index: Int) = editSession { session, now ->
        session.copy(step = index.coerceIn(0, (session.lines.size - 1).coerceAtLeast(0)), updatedAtMs = now)
    }

    fun togglePause() = editSession { session, now ->
        SessionClock.toggleRunWithHangs(session, now)
    }

    fun hangCurrent() {
        state.value.session?.step?.let(::hangLine)
    }

    fun hangLine(index: Int) = editSession { session, now ->
        val line = session.lines.getOrNull(index) ?: return@editSession session
        if (!line.waiting || session.hang.any { it.line == index }) return@editSession session
        val total = line.minutes.toLong() * 60_000L
        val timer = HangSnapshot(line = index, title = line.recipeName,
            endAtMs = now + total, totalMs = total, paused = session.paused,
            remainingMs = if (session.paused) total else 0, pausedByRun = session.paused)
        val next = (index + 1 until session.lines.size)
            .firstOrNull { i -> !session.lines[i].waiting && session.hang.none { it.line == i } }
            ?: (index + 1).coerceAtMost(session.lines.lastIndex)
        session.copy(step = next, hang = session.hang + timer, updatedAtMs = now)
    }

    fun toggleTimer(line: Int) = editSession { session, now ->
        if (session.paused) return@editSession session
        session.copy(hang = session.hang.map { if (it.line == line) SessionClock.toggleHang(it, now) else it },
            updatedAtMs = now)
    }

    fun unhang(line: Int) = editSession { session, now ->
        session.copy(hang = session.hang.filterNot { it.line == line }, updatedAtMs = now)
    }

    private fun editSession(transform: (RunSession, Long) -> RunSession) = app.appScope.launch {
        val updated = repo.transaction {
            val current = repo.loadRunSession() ?: return@transaction null
            transform(current, System.currentTimeMillis()).also { repo.saveRunSession(it) }
        } ?: return@launch
        TimerAlarms.sync(app, updated)
    }

    fun prepareSettle() = app.appScope.launch {
        val session = repo.loadRunSession() ?: return@launch
        val preview = repo.previewSettlement(session, app.matcher, !state.value.pantryOff)
        _state.update { it.copy(preview = preview) }
    }

    fun dismissSettle() { _state.update { it.copy(preview = null) } }

    fun confirmSettle() = app.appScope.launch {
        val session = repo.loadRunSession() ?: return@launch
        val prepKeys = state.value.meals.firstOrNull { it.meal == session.meal }
            ?.prep.orEmpty().map { prepKey(session.meal, it.name, it.unit) }.toSet()
        val expected = state.value.preview ?: return@launch
        val result = repo.settleRun(session, expected, app.matcher, !state.value.pantryOff)
        when (result.status) {
            SettleStatus.PreviewChanged -> {
                _state.update { it.copy(preview = result.preview) }
                message("清单已更新，请再次确认")
            }
            SettleStatus.Settled, SettleStatus.AlreadySettled -> {
                TimerAlarms.cancelAll(app, session)
                CookingForegroundService.stop(app)
                _state.update { it.copy(preview = null) }
                checked.update { it - prepKeys }
                repo.metaSetJson(CHECKED_KEY, ListSerializer(String.serializer()), checked.value.sorted())
                message("已结算")
            }
        }
    }

    companion object { private const val CHECKED_KEY = "schedule_prep_checked" }
}
