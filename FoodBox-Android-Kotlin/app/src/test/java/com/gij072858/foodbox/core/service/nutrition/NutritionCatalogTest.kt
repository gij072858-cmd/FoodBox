package com.gij072858.foodbox.core.service.nutrition

import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.testing.FileAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 用例照搬 FoodBox-Go internal/services/nutrition/{catalog,units,purine}_test.go 中与菜式估算相关的部分
class NutritionCatalogTest {

    private val c = NutritionCatalog.load(FileAssetSource)

    private fun approx(label: String, got: Double, want: Double) = assertEquals(label, want, got, 1e-6)

    // ---- catalog_test.go

    @Test
    fun catalogLoads() {
        assertTrue("size = ${c.size}", c.size >= 1000)
        val e = assertNotNull(c.lookup("鸡蛋")).let { c.lookup("鸡蛋")!! }
        assertEquals(139.0, e.energyKcal!!, 0.0)
        assertEquals(0.87, e.edibleFactor!!, 0.0)
        assertNull(c.lookup("表里没有的食材"))
    }

    @Test
    fun aliasLookup() {
        for ((alias, canonical) in listOf("大蒜" to "蒜", "西红柿" to "番茄", "马铃薯" to "土豆", "白砂糖" to "白糖")) {
            val a = c.lookup(alias)
            val b = c.lookup(canonical)
            assertNotNull(alias, a)
            assertNotNull(canonical, b)
            assertEquals(alias, b!!.name, a!!.name)
        }
    }

    @Test
    fun recipeAggregation() {
        val rec = Recipe(
            baseServings = 1,
            ingredients = listOf(
                Ingredient(name = "鸡蛋", amount = 2.0, unit = "个", required = true, grams = 100.0),
                Ingredient(name = "番茄", amount = 1.0, unit = "个", required = true, grams = 200.0),
                Ingredient(name = "盐", amount = 1.0, unit = "茶匙", seasoning = true, grams = 3.0),
            ),
        )
        val got = c.recipe(rec)
        approx("kcal", got.kcal, 139 * 0.87 + 15 * 0.97 * 2)
        approx("protein", got.proteinG, 13.1 * 0.87 + 0.9 * 0.97 * 2)
        approx("fat", got.fatG, 8.6 * 0.87 + 0.2 * 0.97 * 2)
        approx("carb", got.carbG, 2.4 * 0.87 + 3.3 * 0.97 * 2)
        approx("sodium", got.sodiumMg, 131.5 * 0.87 + 9.7 * 0.97 * 2 + 39311 * 0.03)
        approx("purine", got.purineMg, 17 * 0.97 * 2)
        assertEquals(Coverage.FULL, got.coverage)
    }

    @Test
    fun recipePerServing() {
        val rec = Recipe(baseServings = 2, ingredients = listOf(Ingredient(name = "番茄", grams = 200.0)))
        approx("kcal", c.recipe(rec).kcal, 15 * 0.97 * 1)
    }

    @Test
    fun recipeFromUnits() {
        val rec = Recipe(baseServings = 1, ingredients = listOf(Ingredient(name = "鸡蛋", amount = 2.0, unit = "个")))
        val got = c.recipe(rec)
        approx("kcal", got.kcal, 139 * 0.87)
        assertEquals(Coverage.FULL, got.coverage)
    }

    @Test
    fun coveragePartial() {
        val rec = Recipe(
            baseServings = 1,
            ingredients = listOf(
                Ingredient(name = "鸡蛋", grams = 100.0),
                Ingredient(name = "表里没有的食材", grams = 50.0),
            ),
        )
        val got = c.recipe(rec)
        approx("kcal", got.kcal, 139 * 0.87)
        assertEquals(Coverage.PARTIAL, got.coverage)
    }

    @Test
    fun coverageInferred() {
        val rec = Recipe(baseServings = 1, ingredients = listOf(Ingredient(name = "鸡蛋")))
        val got = c.recipe(rec)
        approx("kcal", got.kcal, 139 * 0.87)
        assertEquals(Coverage.PARTIAL, got.coverage)
        val parts = c.breakdown(rec)
        assertEquals(1, parts.size)
        assertTrue(parts[0].inferred)
    }

    @Test
    fun unknownUnit() {
        assertNull(Units.gramsFor("番茄", 1.0, "罐"))
        val rec = Recipe(baseServings = 1, ingredients = listOf(Ingredient(name = "番茄", amount = 1.0, unit = "罐")))
        val got = c.recipe(rec)
        approx("kcal", got.kcal, 15 * 0.97 * 1.5)
        assertEquals(Coverage.PARTIAL, got.coverage)
    }

    @Test
    fun coverageNone() {
        val rec = Recipe(baseServings = 2, ingredients = listOf(Ingredient(name = "不存在的食材", grams = 100.0)))
        val got = c.recipe(rec)
        assertFalse(got.hasData)
        assertEquals(Coverage.NONE, got.coverage)
        val parts = c.breakdown(rec)
        assertEquals(1, parts.size)
        assertFalse(parts[0].matched)
    }

    @Test
    fun recipeEmpty() {
        val got = c.recipe(Recipe())
        assertFalse(got.hasData)
        assertEquals(Coverage.NONE, got.coverage)
    }

    @Test
    fun canonical() {
        assertEquals(c.canonical("蒜"), c.canonical("大蒜"))
        assertEquals("表里没有的食材", c.canonical("表里没有的食材"))
    }

    // ---- units_test.go

    @Test
    fun gramsFor() {
        data class Case(val name: String, val amount: Double, val unit: String, val want: Double)
        val cases = listOf(
            Case("鸡蛋", 1.0, "个", 50.0), Case("鸡蛋", 2.0, "个", 100.0),
            Case("番茄", 1.0, "个", 150.0), Case("番茄", 2.0, "只", 300.0),
            Case("土豆", 0.5, "kg", 500.0), Case("土豆", 1.0, "斤", 500.0), Case("土豆", 2.0, "两", 100.0),
            Case("大米", 1.0, "l", 1000.0), Case("生抽", 10.0, "ml", 10.0), Case("牛奶", 1.0, "杯", 240.0),
            Case("米饭", 1.0, "碗", 200.0), Case("食用油", 1.0, "勺", 10.0), Case("生抽", 1.0, "汤匙", 12.0),
            Case("盐", 1.0, "茶匙", 3.0), Case("盐", 1.0, "小勺", 3.0), Case("蒜", 3.0, "瓣", 15.0),
            Case("葱", 1.0, "根", 40.0), Case("黄瓜", 1.0, "根", 100.0), Case("豆腐", 1.0, "块", 30.0),
            Case("带鱼", 1.0, "条", 40.0), Case("姜", 1.0, "片", 15.0), Case("香菇", 1.0, "朵", 15.0),
            Case("大蒜", 1.0, "头", 40.0), Case("干辣椒", 3.0, "颗", 6.0), Case("大米", 1.0, "粒", 2.0),
            Case("葱", 1.0, "把", 100.0), Case("猪五花", 200.0, "", 200.0), Case("鸡蛋", 1.0, " KG ", 1000.0),
        )
        for (t in cases) {
            val got = Units.gramsFor(t.name, t.amount, t.unit)
            assertNotNull("${t.name} ${t.amount} ${t.unit}", got)
            assertEquals("${t.name} ${t.amount} ${t.unit}", t.want, got!!, 0.0)
        }
    }

    @Test
    fun gramsForUnknownUnit() {
        for (unit in listOf("罐", "包", "袋", "盒", "瓶", "份", "盘", "扎半")) assertNull(unit, Units.gramsFor("番茄", 1.0, unit))
        assertNull(Units.gramsFor("番茄", 0.0, "个"))
    }

    @Test
    fun typicalGrams() {
        val cases = listOf(
            Triple("洋葱", false, 150.0), Triple("小米辣", false, 5.0), Triple("猪油", false, 15.0),
            Triple("鸡蛋", false, 100.0), Triple("盐", true, 3.0), Triple("食用油", true, 15.0),
            Triple("表里没有的食材", false, 150.0), Triple("表里没有的调料", true, 8.0),
        )
        for ((name, seasoning, want) in cases) assertEquals(name, want, Units.typicalGrams(name, seasoning), 0.0)
    }

    @Test
    fun ingredientGrams() {
        assertEquals(
            Units.Grams(120.0, inferred = false, unknownUnit = false),
            Units.ingredientGrams(Ingredient(name = "猪肉", amount = 200.0, unit = "g", grams = 120.0)),
        )
        assertEquals(
            Units.Grams(100.0, inferred = false, unknownUnit = false),
            Units.ingredientGrams(Ingredient(name = "鸡蛋", amount = 2.0, unit = "个")),
        )
        assertEquals(
            Units.Grams(100.0, inferred = true, unknownUnit = true),
            Units.ingredientGrams(Ingredient(name = "鸡蛋", amount = 1.0, unit = "罐")),
        )
        val missing = Units.ingredientGrams(Ingredient(name = "鸡蛋"))
        assertEquals(100.0, missing.grams, 0.0)
        assertTrue(missing.inferred)
    }

    // ---- purine_test.go（不含每日汇总的 PurineNote，留到营养页）

    @Test
    fun levelFromMg() {
        val cases = listOf(
            0.0 to PurineLevel.Low, 49.9 to PurineLevel.Low, 50.0 to PurineLevel.Medium,
            149.9 to PurineLevel.Medium, 150.0 to PurineLevel.High, 415.0 to PurineLevel.High,
        )
        for ((mg, want) in cases) assertEquals("$mg", want, Purine.levelFromMg(mg))
    }

    @Test
    fun catalogLevelFor() {
        val cases = listOf(
            "紫菜" to PurineLevel.High,
            "海苔" to PurineLevel.Low,
            "菜花" to PurineLevel.Low,
            "鸡胸肉" to PurineLevel.Medium,
            "猪肝" to PurineLevel.High,
            "表里没有的食材" to PurineLevel.Unknown,
        )
        for ((name, want) in cases) assertEquals(name, want, c.levelFor(name))
    }

    @Test
    fun dishLevel() {
        assertEquals(PurineLevel.Low, c.dishLevel(listOf("番茄", "鸡蛋")))
        assertEquals(PurineLevel.High, c.dishLevel(listOf("番茄", "猪肝")))
        assertEquals(PurineLevel.Unknown, c.dishLevel(emptyList()))
    }

    @Test
    fun keywordLevel() {
        val cases = listOf(
            "猪肝" to PurineLevel.High, "浓汤" to PurineLevel.High, "排骨" to PurineLevel.Medium,
            "豆腐" to PurineLevel.Medium, "鸡蛋" to PurineLevel.Low, "番茄" to PurineLevel.Low,
            "火鸡面" to PurineLevel.Low, "未知食材" to PurineLevel.Unknown,
        )
        for ((name, want) in cases) assertEquals(name, want, Purine.keywordLevel(name))
    }
}
