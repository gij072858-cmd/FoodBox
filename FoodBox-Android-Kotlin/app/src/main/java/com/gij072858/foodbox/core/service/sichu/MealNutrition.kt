package com.gij072858.foodbox.core.service.sichu

/** The planner stores calories per serving on each dish. */
fun PlanMeal.estimatedCaloriesPerPerson(): Long? {
    val covered = dishes.filter { it.kcal > 0 }
    return if (covered.isEmpty()) null else covered.sumOf { it.kcal.toLong() }
}
