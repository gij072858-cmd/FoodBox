package com.gij072858.foodbox.core.service.schedule

import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.Step
import com.gij072858.foodbox.core.service.matcher.MatcherService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulePlannerTest {
    private val matcher = MatcherService.fromJson("""{"groups":[{"canonical":"番茄","aliases":["西红柿"]},{"canonical":"土豆","aliases":["马铃薯"]}]}""")

    private fun golden() = listOf(
        Recipe(id = 1, name = "青椒肉丝", baseServings = 2, steps = listOf(
            Step(orderIndex = 1, instruction = "青椒切丝", durationMinutes = 2.0, resources = listOf("board")),
            Step(orderIndex = 2, instruction = "滑炒肉丝", durationMinutes = 5.0, resources = listOf("stove")),
            Step(orderIndex = 3, instruction = "装盘", durationMinutes = 1.0, resources = listOf("hand")),
        )),
        Recipe(id = 2, name = "番茄蛋汤", baseServings = 2, steps = listOf(
            Step(orderIndex = 1, instruction = "打蛋", durationMinutes = 2.0, resources = listOf("hand")),
            Step(orderIndex = 2, instruction = "煮汤", durationMinutes = 3.0, resources = listOf("stove")),
        )),
        Recipe(id = 3, name = "清炖牛腩", baseServings = 3, steps = listOf(
            Step(orderIndex = 1, instruction = "牛腩切块", durationMinutes = 3.0, resources = listOf("board")),
            Step(orderIndex = 2, instruction = "小火炖", durationMinutes = 10.0, resources = listOf("waiting")),
            Step(orderIndex = 3, instruction = "调味", durationMinutes = 1.0),
        )),
    )

    @Test fun desktopGoldenTimeline() {
        val timeline = SchedulePlanner.buildTimeline(golden(), mapOf(3L to 4), 2)
        assertEquals(14, timeline.totalMinutes)
        assertEquals(27, timeline.serialMinutes)
        assertEquals(13, timeline.savedMinutes)
        assertEquals(listOf("灶台 1", "灶台 2", "案板 1", "案板 2", "动手 1", "等待 1"),
            timeline.lanes.map { it.label })
        assertEquals(listOf(2 to 7, 2 to 5, 0 to 2, 0 to 3, 0 to 14, 3 to 13),
            timeline.lanes.map { it.start to it.end })
        assertEquals(listOf(0, 0, 0, 2, 2, 3, 7, 13), timeline.steps.map { it.start })
        assertEquals(4, timeline.steps.first { it.recipeId == 3L }.servings)
        assertEquals(1, SchedulePlanner.runLines(timeline).count { it.waiting })
        assertEquals(timeline, SchedulePlanner.buildTimeline(golden(), mapOf(3L to 4), 2))
    }

    @Test fun stoveCapacityOneThroughFour() {
        val dishes = (1L..4L).map { id -> Recipe(id = id, name = "$id", steps = listOf(
            Step(orderIndex = 1, durationMinutes = 5.0, resources = listOf("stove")))) }
        assertEquals(listOf(20, 10, 10, 5), (1..4).map { SchedulePlanner.buildTimeline(dishes, stoveCount = it).totalMinutes })
        assertEquals(2, SchedulePlanner.buildTimeline(dishes, stoveCount = 0).stoveCount)
        assertEquals(4, SchedulePlanner.buildTimeline(dishes, stoveCount = 9).stoveCount)
    }

    @Test fun stepRulesMatchGo() {
        assertEquals(listOf(1, 1, 1, 2, 3, 1440),
            listOf(null, 0.0, -3.0, 2.4, 2.6, 6000.0).map { SchedulePlanner.stepMinutes(Step(durationMinutes = it)) })
        assertEquals("stove", SchedulePlanner.primaryResource(listOf(" WAITING ", "Stove")))
        assertTrue(SchedulePlanner.isWaiting(listOf("stove", "waiting")))
        assertEquals(0, SchedulePlanner.buildTimeline(emptyList()).totalMinutes)
    }

    @Test fun prepAliasesGroupsAndActualServings() {
        val recipes = listOf(
            Recipe(id = 1, name = "炒蛋", baseServings = 2, ingredients = listOf(
                Ingredient("番茄", 2.0, "个", required = true),
                Ingredient("鸡蛋", 3.0, "个", required = true),
                Ingredient("盐", 2.0, "g", required = true, seasoning = true))),
            Recipe(id = 2, name = "汤", baseServings = 2, ingredients = listOf(
                Ingredient("西红柿", 1.0, "个", required = true),
                Ingredient("香菜", 1.0, "把", required = false))),
        )
        val items = listOf(
            Item(id = 1, name = "西红柿", quantityMode = QuantityMode.Precise, quantity = 4.0, unit = "个"),
            Item(id = 2, name = "鸡蛋", quantityMode = QuantityMode.Granular, granularLevel = GranularLevel.Some),
        )
        val prep = SchedulePlanner.buildPrep(SchedulePlanner.scaleIngredients(recipes, mapOf(1L to 4)), items, matcher)
        assertEquals(3, prep.size)
        assertEquals(5.0, prep.first { it.name == "番茄" }.needed, 0.0001)
        assertEquals(1.0, prep.first { it.name == "番茄" }.missing, 0.0001)
        assertEquals(0.0, prep.first { it.name == "鸡蛋" }.missing, 0.0001)
        assertEquals("seasoning", prep.first { it.name == "盐" }.group)
        assertEquals(listOf("生鲜", "调料"), SchedulePlanner.groupPrep(prep).map { it.title })
        assertFalse(prep.any { it.name == "香菜" })
    }

    @Test fun deductionPreciseCoarseMissingAndUnits() {
        val recipes = listOf(Recipe(id = 1, name = "土豆丝", baseServings = 2, ingredients = listOf(
            Ingredient("土豆", 2.0, "个", required = true),
            Ingredient("洋葱", 1.0, "个", required = true),
            Ingredient("牛奶", 200.0, "ml", required = true),
            Ingredient("青椒", 60.0, "g", required = true),
            Ingredient("盐", 1.0, "g", required = true, seasoning = true))),
        )
        val items = listOf(
            Item(id = 10, name = "马铃薯", quantityMode = QuantityMode.Precise, quantity = 4.0, unit = "个"),
            Item(id = 11, name = "洋葱", quantityMode = QuantityMode.Granular, granularLevel = GranularLevel.Plenty),
            Item(id = 12, name = "牛奶", quantityMode = QuantityMode.Precise, quantity = 2.0, unit = "盒"),
        )
        val changes = SchedulePlanner.planDeduction(SchedulePlanner.scaleIngredients(recipes, mapOf(1L to 4)), items, matcher)
        val potato = changes.first { it.name == "马铃薯" }
        assertTrue(potato.depleted)
        assertEquals(0.0, potato.after, 0.0001)
        assertEquals(GranularLevel.Some, changes.first { it.name == "洋葱" }.afterLevel)
        assertEquals("单位不同", changes.first { it.name == "牛奶" }.reason)
        assertEquals("不在仓库", changes.first { it.name == "青椒" }.reason)
        assertFalse(changes.any { it.name == "盐" })
    }
}
