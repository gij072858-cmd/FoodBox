package com.gij072858.foodbox.core.service.sichu

import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.matcher.*
import com.gij072858.foodbox.core.service.pantry.PantryFilter
import com.gij072858.foodbox.core.service.pantry.PantryRules

/** Application policies ported from m5_sichu.go; kept pure so inventory and time boundaries can be tested. */
object SichuPolicies {
    fun smartCounts(servings: Int) = when {
        servings <= 1 -> DishCounts(1,1,0)
        servings <= 2 -> DishCounts(1,1,1)
        servings <= 4 -> DishCounts(2,1,1)
        else -> DishCounts(2,2,1)
    }
    fun recent(records: List<Record>, now: Long) = records.filter { it.recipeId != 0L && it.completedAt >= now - 72*3600 }.map { it.recipeId }.toSet()
    fun inventory(input: PlanInput, items: List<Item>, matcher: MatcherService, policy: Int, off: Boolean): PlanInput {
        if(off) return input.copy(stock = null)
        val stock = matcher.stockSet(items) + items.filter { !it.isDepleted }.map { it.name.trim().lowercase() }
        val base = input.copy(stock = stock)
        if(policy == 0) return base.copy(recipes = if(stock.isEmpty()) emptyList() else input.recipes.filter { matcher.matchWithStock(it,stock).status == MatchStatus.CanCook })
        return base
    }
    fun expiring(input: PlanInput, items: List<Item>, matcher: MatcherService): PlanInput {
        val expiring = items.filter { PantryRules.expiryFilter(it, input.now.epochSecond) == PantryFilter.Expiring }
            .map { matcher.canonical(it.name) }.toSet()
        if(expiring.isEmpty()) return input
        val subset = input.copy(recipes = input.recipes.filter { r -> r.ingredients.any { it.required && matcher.canonical(it.name) in expiring } })
        return try { SichuPlanner.plan(subset); subset } catch (_: IllegalArgumentException) { input }
    }
}
