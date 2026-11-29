package com.gij072858.foodbox.core.service.sichu

import java.time.LocalDate
import com.gij072858.foodbox.core.service.nutrition.DayIntake
import com.gij072858.foodbox.core.service.nutrition.Nutrients
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MealNutritionTest {
    @Test fun eachMealUsesItsOwnPerServingEstimate() {
        val lunch = PlanMeal("午餐", dishes = listOf(PlanDish(kcal = 240), PlanDish(kcal = 160)))
        val dinner = PlanMeal("晚餐", dishes = listOf(PlanDish(kcal = 560), PlanDish()))
        assertEquals(400L, lunch.estimatedCaloriesPerPerson())
        assertEquals(560L, dinner.estimatedCaloriesPerPerson())
        assertNull(PlanMeal("早餐", dishes = listOf(PlanDish())).estimatedCaloriesPerPerson())
    }

    @Test fun missingIntakeIsDistinctFromAKnownZero() {
        val date = LocalDate.of(2026, 11, 27)
        assertNull(DayIntake(date).estimate)
        assertNull(DayIntake(date, dishes = 1, uncovered = 1).estimate)
        val observed = DayIntake(date, nutrients = Nutrients(), dishes = 1, full = 1)
        assertEquals(0.0, requireNotNull(observed.estimate).kcal, 0.0)
        assertEquals(0.0, requireNotNull(observed.purineEstimate), 0.0)
        assertNull(observed.copy(purineMissing = 1).purineEstimate)
    }
}
