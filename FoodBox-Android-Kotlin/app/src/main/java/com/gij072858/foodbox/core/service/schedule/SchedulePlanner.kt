package com.gij072858.foodbox.core.service.schedule

import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.PrepGroup
import com.gij072858.foodbox.core.domain.PrepGroups
import com.gij072858.foodbox.core.domain.PrepLine
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.Resources
import com.gij072858.foodbox.core.domain.RunLine
import com.gij072858.foodbox.core.domain.StockChange
import com.gij072858.foodbox.core.domain.Step
import com.gij072858.foodbox.core.domain.Timeline
import com.gij072858.foodbox.core.domain.TimelineLane
import com.gij072858.foodbox.core.domain.TimelineStep
import com.gij072858.foodbox.core.domain.PantryZone
import com.gij072858.foodbox.core.domain.StapleNames
import com.gij072858.foodbox.core.domain.prepGroupTitle
import com.gij072858.foodbox.core.domain.zoneOf
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.pantry.StockUnits
import kotlin.math.max

/** Direct Kotlin port of FoodBox-Go internal/services/schedule. */
object SchedulePlanner {
    const val DEFAULT_STOVES = 2
    const val MAX_STOVES = 4
    const val BOARD_COUNT = 2
    private const val MAX_MINUTES = 24 * 60

    fun clampStoves(count: Int): Int = when {
        count < 1 -> DEFAULT_STOVES
        count > MAX_STOVES -> MAX_STOVES
        else -> count
    }

    fun stepMinutes(step: Step): Int {
        val value = step.durationMinutes ?: return 1
        if (value.isNaN() || value > MAX_MINUTES) return MAX_MINUTES
        return (value + 0.5).toInt().coerceAtLeast(1)
    }

    fun primaryResource(resources: List<String>): String =
        listOf(Resources.STOVE, Resources.BOARD, Resources.HAND, Resources.WAITING)
            .firstOrNull { want -> resources.any { it.trim().equals(want, ignoreCase = true) } }
            ?: Resources.HAND

    fun isWaiting(resources: List<String>): Boolean =
        resources.any { it.trim().equals(Resources.WAITING, ignoreCase = true) }

    private data class DishState(
        val recipe: Recipe,
        val steps: List<Step>,
        val index: Int,
        val servings: Int,
        var next: Int = 0,
        var ready: Int = 0,
        var remaining: Int = 0,
    )

    private data class Placed(
        val dish: Int,
        val recipe: Recipe,
        val step: Step,
        val index: Int,
        val servings: Int,
        val start: Int,
        val end: Int,
        val resource: String,
    )

    fun buildTimeline(recipes: List<Recipe>, servings: Map<Long, Int> = emptyMap(), stoveCount: Int = DEFAULT_STOVES): Timeline {
        val stoves = clampStoves(stoveCount)
        val states = recipes.mapNotNull { recipe ->
            val steps = recipe.steps.sortedWith(compareBy<Step> { it.orderIndex })
            if (steps.isEmpty()) null else DishState(
                recipe = recipe,
                steps = steps,
                index = 0,
                servings = servings[recipe.id]?.takeIf { it > 0 } ?: recipe.baseServings,
                remaining = steps.sumOf(::stepMinutes),
            )
        }.mapIndexed { index, state -> state.copy(index = index) }
        val serial = states.sumOf { it.remaining }
        if (states.isEmpty()) return Timeline(stoveCount = stoves)

        val placed = ArrayList<Placed>(states.sumOf { it.steps.size })
        var total = 0
        repeat(states.sumOf { it.steps.size }) {
            val state = states.filter { it.next < it.steps.size }.maxByOrNull { it.remaining } ?: return@repeat
            val step = state.steps[state.next]
            val duration = stepMinutes(step)
            val resource = primaryResource(step.resources)
            val start = earliestFit(placed, resource, stoves, state.ready, duration)
            val point = Placed(state.index, state.recipe, step, state.next, state.servings,
                start, start + duration, resource)
            placed += point
            state.next++
            state.ready = point.end
            state.remaining -= duration
            total = max(total, point.end)
        }
        return Timeline(
            lanes = buildLanes(placed),
            steps = placed.sortedWith(placedOrder).map { it.toTimelineStep(includeOrder = true) },
            totalMinutes = total,
            serialMinutes = serial,
            savedMinutes = (serial - total).coerceAtLeast(0),
            stoveCount = stoves,
        )
    }

    private val placedOrder = compareBy<Placed>({ it.start }, { it.dish }, { it.index })

    private fun Placed.toTimelineStep(includeOrder: Boolean): TimelineStep = TimelineStep(
        recipeId = recipe.id, recipeName = recipe.name,
        order = if (includeOrder) dish else 0, stepIndex = step.orderIndex,
        servings = servings, instruction = step.instruction, start = start, end = end,
        resource = resource, resources = step.resources, waiting = isWaiting(step.resources),
    )

    private fun earliestFit(placed: List<Placed>, resource: String, stoves: Int, floor: Int, duration: Int): Int {
        val capacity = when (resource) {
            Resources.STOVE -> stoves
            Resources.BOARD -> BOARD_COUNT
            else -> 0
        }
        var minute = floor
        if (capacity == 0) return minute
        repeat(4 * MAX_MINUTES) {
            val ends = placed.asSequence().filter { it.resource == resource && it.start < minute + duration && it.end > minute }
                .map { it.end }.sorted().toList()
            if (ends.size < capacity) return minute
            minute = ends[ends.size - capacity]
        }
        return minute
    }

    private class LaneSlot(val resource: String, var start: Int, var end: Int) {
        val steps = ArrayList<TimelineStep>()
    }

    private fun buildLanes(placed: List<Placed>): List<TimelineLane> {
        val byResource = LinkedHashMap<String, MutableList<LaneSlot>>()
        for (point in placed.sortedWith(placedOrder)) {
            val slots = byResource.getOrPut(point.resource) { ArrayList() }
            val slot = slots.firstOrNull { it.end <= point.start } ?: LaneSlot(point.resource, point.start, 0).also { slots += it }
            slot.steps += point.toTimelineStep(includeOrder = false)
            slot.end = max(slot.end, point.end)
            slot.start = minOf(slot.start, point.start)
        }
        return listOf(Resources.STOVE, Resources.BOARD, Resources.HAND, Resources.WAITING).flatMap { resource ->
            byResource[resource].orEmpty().mapIndexed { i, slot ->
                val name = when (resource) {
                    Resources.STOVE -> "灶台"
                    Resources.BOARD -> "案板"
                    Resources.WAITING -> "等待"
                    else -> "动手"
                }
                TimelineLane(resource, i + 1, "$name ${i + 1}", slot.start, slot.end, slot.steps)
            }
        }
    }

    fun runLines(timeline: Timeline): List<RunLine> = timeline.steps.map { step ->
        RunLine(step.recipeId, step.recipeName, step.stepIndex,
            step.instruction.ifEmpty { "${step.recipeName} · 第 ${step.stepIndex} 步" }, step.minutes, step.waiting)
    }

    /** M2's explicit serving extension. The Go planner receives these recipe values unchanged. */
    fun scaleIngredients(recipes: List<Recipe>, servings: Map<Long, Int>): List<Recipe> = recipes.map { recipe ->
        val base = recipe.baseServings.takeIf { it > 0 } ?: 2
        val actual = servings[recipe.id]?.takeIf { it > 0 } ?: base
        val factor = actual.toDouble() / base
        recipe.copy(ingredients = recipe.ingredients.map { ingredient ->
            ingredient.copy(amount = ingredient.amount * factor, grams = ingredient.grams?.times(factor))
        })
    }

    private class ItemIndex(items: List<Item>, private val matcher: MatcherService) {
        private val byCanonical = items.filterNot { it.isDepleted }.groupBy { matcher.canonical(it.name) }
            .mapValues { (_, list) -> list.sortedBy { it.id } }
        fun canonical(name: String): String = matcher.canonical(name)
        fun stock(name: String): List<Item> = byCanonical[canonical(name)].orEmpty()
    }

    private class PrepAcc(val name: String, var unit: String, val seasoning: Boolean) {
        var needed = 0.0
        val recipes = ArrayList<String>()
    }

    fun buildPrep(recipes: List<Recipe>, items: List<Item>, matcher: MatcherService): List<PrepLine> {
        val index = ItemIndex(items, matcher)
        val byKey = LinkedHashMap<Pair<String, String>, PrepAcc>()
        for (recipe in recipes) for (ingredient in recipe.ingredients) {
            if (!ingredient.required) continue
            val key = index.canonical(ingredient.name) to StockUnits.scale(ingredient.unit).key
            val acc = byKey.getOrPut(key) {
                PrepAcc(ingredient.name.trim(), ingredient.unit, ingredient.seasoning)
            }
            if (ingredient.amount > 0) acc.needed += StockUnits.convert(ingredient.amount, ingredient.unit, acc.unit) ?: 0.0
            if (recipe.name !in acc.recipes) acc.recipes += recipe.name
        }
        return byKey.values.map { acc ->
            val stock = index.stock(acc.name)
            var precise = 0.0
            var hasGranular = false
            for (item in stock) {
                if (item.quantityMode != QuantityMode.Precise || item.quantity == null) {
                    hasGranular = true
                } else {
                    precise += StockUnits.convert(item.quantity, item.unit, acc.unit) ?: 0.0
                }
            }
            val missing = if (hasGranular) 0.0 else (acc.needed - precise).coerceAtLeast(0.0)
            val group = when {
                acc.seasoning -> "seasoning"
                stock.isNotEmpty() -> if (zoneOf(stock.first()) == PantryZone.Staple) "staple" else "fresh"
                acc.name in StapleNames -> "staple"
                else -> "fresh"
            }
            PrepLine(acc.name, acc.needed, acc.unit, acc.recipes, stock.isNotEmpty(), precise,
                missing, group, acc.seasoning, rawMeatName(acc.name))
        }.sortedWith(compareBy<PrepLine>({ PrepGroups.indexOf(it.group).let { i -> if (i < 0) PrepGroups.size else i } },
            { it.name }, { it.unit }))
    }

    fun groupPrep(lines: List<PrepLine>): List<PrepGroup> = PrepGroups.mapNotNull { group ->
        lines.filter { it.group == group }.takeIf { it.isNotEmpty() }?.let { PrepGroup(group, prepGroupTitle(group), it) }
    }

    private fun rawMeatName(name: String): Boolean = "蛋" !in name &&
        listOf("肉", "鱼", "虾", "蟹", "贝", "蛤", "鱿", "排骨", "鸡胸", "鸡腿", "鸡翅",
            "鸭", "鹅", "猪", "羊", "培根", "火腿", "香肠", "牛腩", "里脊").any { it in name }

    private class DeductionAcc(val item: Item) {
        var amount = 0.0
        var hasAmount = false
        val recipes = ArrayList<String>()
    }

    fun planDeduction(recipes: List<Recipe>, items: List<Item>, matcher: MatcherService): List<StockChange> {
        val index = ItemIndex(items, matcher)
        val byId = LinkedHashMap<Long, DeductionAcc>()
        val skipped = ArrayList<StockChange>()
        val skipSeen = HashSet<String>()
        fun addSkipped(name: String, reason: String) {
            if (skipSeen.add("$name|$reason")) skipped += StockChange(0, name.trim(), "", false, skipped = true, reason = reason)
        }
        fun account(item: Item, recipe: Recipe): DeductionAcc = byId.getOrPut(item.id) { DeductionAcc(item) }.also {
            if (recipe.name !in it.recipes) it.recipes += recipe.name
        }
        for (recipe in recipes) for (ingredient in recipe.ingredients) {
            if (!ingredient.required || ingredient.seasoning) continue
            val stock = index.stock(ingredient.name)
            if (stock.isEmpty()) {
                addSkipped(ingredient.name, "不在仓库")
                continue
            }
            val granular = stock.firstOrNull { it.quantityMode != QuantityMode.Precise || it.quantity == null }
            if (!ingredient.amount.isFinite() || ingredient.amount <= 0) {
                if (granular != null) account(granular, recipe) else addSkipped(ingredient.name, "没写用量")
                continue
            }
            val precise = stock.filter {
                it.quantityMode == QuantityMode.Precise && it.quantity != null &&
                    StockUnits.convert(1.0, it.unit, ingredient.unit) != null
            }
            var remaining = ingredient.amount
            for (item in precise) {
                if (remaining <= 0.0001) break
                val factor = requireNotNull(StockUnits.convert(1.0, item.unit, ingredient.unit))
                val available = (requireNotNull(item.quantity) - (byId[item.id]?.amount ?: 0.0)).coerceAtLeast(0.0)
                val used = minOf(available, remaining / factor)
                if (used <= 0.0) continue
                val acc = account(item, recipe)
                acc.amount += used
                acc.hasAmount = true
                remaining -= used * factor
            }
            if (remaining > 0.0001 && granular != null) account(granular, recipe)
            else if (precise.isEmpty()) addSkipped(ingredient.name, "单位不同")
        }
        val changes = byId.values.sortedBy { it.item.id }.map { acc ->
            val item = acc.item
            if (item.quantityMode == QuantityMode.Precise && item.quantity != null) {
                val left = item.quantity - acc.amount
                val depleted = acc.hasAmount && left <= 0.0001
                StockChange(item.id, item.name, item.unit, true, before = item.quantity,
                    after = if (!acc.hasAmount) item.quantity else if (depleted) 0.0 else left,
                    depleted = depleted, recipes = acc.recipes,
                    skipped = !acc.hasAmount, reason = if (acc.hasAmount) "" else "没写用量")
            } else {
                val before = item.granularLevel.takeIf { it != GranularLevel.Unset } ?: GranularLevel.Some
                val after = when (before) {
                    GranularLevel.Plenty -> GranularLevel.Some
                    GranularLevel.Some -> GranularLevel.Low
                    else -> GranularLevel.Unset
                }
                StockChange(item.id, item.name, item.unit, false, beforeLevel = before,
                    afterLevel = after, depleted = before == GranularLevel.Low, recipes = acc.recipes)
            }
        }
        return changes + skipped
    }
}
