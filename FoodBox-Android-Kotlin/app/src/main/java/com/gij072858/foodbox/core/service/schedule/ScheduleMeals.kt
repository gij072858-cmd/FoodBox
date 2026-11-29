package com.gij072858.foodbox.core.service.schedule

import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.RunSession
import com.gij072858.foodbox.core.domain.RunStepSnapshot
import com.gij072858.foodbox.core.domain.ScheduleItem

object ScheduleMeals {
    val planned = listOf("早餐", "午餐", "晚餐")

    fun title(meal: String) = meal.ifBlank { "未分餐" }

    fun group(queue: List<ScheduleItem>): Map<String, List<ScheduleItem>> =
        queue.groupBy { it.meal }.toList().sortedBy { (meal, _) ->
            planned.indexOf(meal).takeIf { it >= 0 } ?: planned.size
        }.toMap()

    fun start(
        meal: String,
        queue: List<ScheduleItem>,
        recipes: Map<Long, Recipe>,
        stoveCount: Int,
        now: Long,
    ): RunSession? {
        val rows = queue.filter { it.meal == meal && it.recipeId in recipes }
        val dishes = rows.map { recipes.getValue(it.recipeId) }
        val servings = rows.associate { it.recipeId to it.servings }
        val timeline = SchedulePlanner.buildTimeline(dishes, servings, stoveCount)
        if (timeline.steps.isEmpty()) return null
        val steps = dishes.associate { dish -> dish.id to dish.steps.associateBy { it.orderIndex } }
        val lines = timeline.steps.map { step ->
            val source = steps.getValue(step.recipeId)
            RunStepSnapshot(
                step.recipeId, step.recipeName, step.stepIndex, source.size,
                step.instruction.ifEmpty { "${step.recipeName} · 第 ${step.stepIndex} 步" },
                source[step.stepIndex]?.completionCue.orEmpty(), step.minutes, step.waiting,
            )
        }
        return RunSession(
            recipeIds = rows.map { it.recipeId }, meal = meal, startedAtMs = now,
            updatedAtMs = now, lines = lines, servings = servings, totalMinutes = timeline.totalMinutes,
            timeline = timeline,
        )
    }
}
