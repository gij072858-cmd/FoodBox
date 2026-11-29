package com.gij072858.foodbox.core.service

import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.sichu.*
import com.gij072858.foodbox.core.service.nutrition.*
import com.gij072858.foodbox.core.service.review.*
import com.gij072858.foodbox.core.service.ai.DeepSeekClient
import com.gij072858.foodbox.testing.FileAssetSource
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

/** Fixed examples from Go plan_test.go, energy_test.go and review_test.go. */
class M3ServicesTest {
    private val catalog = NutritionCatalog.load(FileAssetSource)
    private val now = Instant.parse("2026-11-05T12:00:00Z")
    private fun recipe(id: Long, name: String, category: String, cuisine: String = "家常菜", vararg ingredients: String) =
        Recipe(id = id,name = name,mainCategory = category,cuisine = cuisine,baseServings = 2,durationMinutes = 20.0,
            ingredients = ingredients.map { Ingredient(it,100.0,"g",required = true) })
    private val recipes = listOf(recipe(1,"青椒肉丝","猪肉",ingredients = arrayOf("猪肉","青椒")),
        recipe(2,"香煎鸡胸","鸡肉",ingredients = arrayOf("鸡胸肉","黑胡椒")),recipe(3,"红烧肉","猪肉",ingredients = arrayOf("五花肉","冰糖")),
        recipe(4,"清蒸鲈鱼","鱼类",ingredients = arrayOf("鲈鱼","葱")),recipe(5,"蒜蓉西兰花","蔬菜",ingredients = arrayOf("西兰花","大蒜")),
        recipe(6,"香菇青菜","菌菇",ingredients = arrayOf("香菇","青菜")),recipe(7,"醋溜白菜","蔬菜",ingredients = arrayOf("白菜","醋")),
        recipe(8,"番茄蛋花汤","蛋类","汤羹","番茄","鸡蛋"),recipe(9,"紫菜蛋花汤","蛋类","汤羹","紫菜","鸡蛋"),
        recipe(10,"冬瓜排骨汤","猪肉","汤羹","冬瓜","排骨"),recipe(11,"黄金蛋炒饭","主食",ingredients = arrayOf("米饭","鸡蛋","胡萝卜")),
        recipe(12,"番茄牛肉面","主食",ingredients = arrayOf("面条","牛肉","番茄")),
        recipe(14,"口水鸡（川味）","鸡肉",ingredients = arrayOf("鸡腿","辣椒")).copy(versionGroup = "口水鸡"),
        recipe(15,"口水鸡（粤味）","鸡肉",ingredients = arrayOf("鸡腿","芝麻")).copy(versionGroup = "口水鸡"),
        recipe(16,"万能蘸酱","蔬菜",ingredients = arrayOf("酱油","蒜")).copy(isDish = false),
        recipe(18,"宫保鸡丁","鸡肉",ingredients = arrayOf("鸡腿","花生米")),recipe(20,"猪肝汤","猪肉","汤羹","猪肝","菠菜"),
        recipe(21,"番茄豆腐汤","豆制品","汤羹","番茄","豆腐"),recipe(22,"冬瓜海带汤","蔬菜","汤羹","冬瓜","海带"),
        recipe(23,"清炒时蔬","蔬菜",ingredients = arrayOf("时蔬")),recipe(24,"家常豆腐","豆制品",ingredients = arrayOf("豆腐","青椒")))
    private fun input() = PlanInput(recipes,now = now,meals = listOf("午餐"),catalog = catalog)
    @Test fun matchesActualGoPlannerAcrossThirteenScenarios() {
        val fixture = Json.parseToJsonElement(javaClass.getResource("/m3/planner-go.json")!!.readText()).jsonObject
        val recipes = fixture.getValue("recipes").jsonArray.map { row ->
            com.gij072858.foodbox.core.data.FoodBoxJson.decodeFromJsonElement(Recipe.serializer(),row).copy(id = row.jsonObject.getValue("id").jsonPrimitive.long)
        }
        fixture.getValue("scenarios").jsonArray.forEach { row ->
            val name = row.jsonObject.getValue("name").jsonPrimitive.content
            val base = input().copy(recipes = recipes,catalog = null,exploreRatio = 0.0)
            val input = when(name) {
                "halal" -> base.copy(profile = SichuProfile(restrictions = "halal"))
                "vegetarian" -> base.copy(profile = SichuProfile(restrictions = "vegetarian"))
                "peanut" -> base.copy(profile = SichuProfile(allergens = "peanut"))
                "gout" -> base.copy(profile = SichuProfile(healthTags = "gout"))
                "acute" -> base.copy(profile = SichuProfile(healthTags = "gout",healthStages = """{"gout":"goutAcute"}"""))
                "custom" -> base.copy(style = "custom",counts = DishCounts(2,1,0))
                "oneBowl" -> base.copy(style = "oneBowl")
                "safe" -> base.copy(favorites = setOf(2,5,8),exploreRatio = 0.0)
                "explore" -> base.copy(favorites = setOf(2,5,8),exploreRatio = 1.0)
                "stock" -> base.copy(stock = setOf("鸡胸肉","黑胡椒","青菜"))
                "recent" -> base.copy(lastCooked = mapOf(1L to now.epochSecond-86400,5L to now.epochSecond-86400))
                "twoMeals" -> base.copy(meals = listOf("午餐","晚餐"))
                else -> base
            }
            assertEquals(name,row.jsonObject.getValue("ids").jsonArray.map { it.jsonPrimitive.long },SichuPlanner.plan(input).dishes.map { it.recipeId })
        }
    }
    @Test fun inventoryPoliciesHonorAliasesDepletedAndRecentBoundary() {
        val matcher = com.gij072858.foodbox.core.service.matcher.MatcherService.fromJson("""{"groups":[{"canonical":"蒜","aliases":["大蒜"]}]}""")
        val dish = Recipe(id = 1,name = "蒜",mainCategory = "蔬菜",ingredients = listOf(Ingredient("大蒜",required = true)))
        val input = input().copy(recipes = listOf(dish),style = "custom",counts = DishCounts(0,1,0))
        val items = listOf(Item(name = "蒜",expireAt = now.epochSecond+86400))
        assertEquals(1,SichuPolicies.inventory(input,items,matcher,0,false).recipes.size)
        assertTrue(SichuPolicies.inventory(input,items.map { it.copy(isDepleted = true) },matcher,0,false).recipes.isEmpty())
        assertNull(SichuPolicies.inventory(input,emptyList(),matcher,0,true).stock)
        assertEquals(input.recipes,SichuPolicies.expiring(input,items,matcher).recipes)
        val records = listOf(Record(recipeId = 1,completedAt = now.epochSecond-72*3600),Record(recipeId = 2,completedAt = now.epochSecond-72*3600-1))
        assertEquals(setOf(1L),SichuPolicies.recent(records,now.epochSecond))
        assertEquals(DishCounts(1,1,0),SichuPolicies.smartCounts(1))
        assertEquals(DishCounts(2,1,1),SichuPolicies.smartCounts(3))
    }
    @Test fun deterministicAndSameGoOrder() {
        val input = input()
        val first = SichuPlanner.plan(input)
        assertEquals(listOf(1L,5L,8L),first.dishes.map { it.recipeId })
        assertEquals(first,SichuPlanner.plan(input.copy(recipes = recipes.reversed())))
        assertTrue(first.dishes.all { it.kcal > 0 })
    }
    @Test fun hardLimitsFilterAllIngredientsIncludingSeasonings() {
        val cases = listOf(SichuProfile(restrictions = "halal") to listOf("猪","排骨","五花"),
            SichuProfile(restrictions = "vegetarian") to listOf("肉","鸡","鱼","蛋"),
            SichuProfile(allergens = "peanut") to listOf("花生"),SichuProfile(healthTags = "gout") to listOf("肝","浓汤"))
        cases.forEach { (p,bad) ->
            val request = input().copy(profile = p)
            val legal = SichuPlanner.legalRecipes(request)
            legal.forEach { r -> assertFalse(r.name,bad.any { word -> (listOf(r.name) + r.ingredients.map { it.name }).any { word in it } }) }
            SichuPlanner.validate(SichuPlanner.plan(request),request)
        }
        val sauce = recipe(99,"清炒菜","蔬菜",ingredients = arrayOf("白菜")).copy(ingredients = listOf(Ingredient("酱油",seasoning = true)))
        assertTrue(SichuPlanner.legalRecipes(input().copy(recipes = listOf(sauce),profile = SichuProfile(allergens = "soy"))).isEmpty())
    }
    @Test fun dinerLimitsAndImportedDiseaseStagesApplyToWholeTable() {
        val input = input().copy(diners = listOf(MemberProfile(name = "家人",role = "adult",healthTags = "gout",healthStages = """{"gout":"goutAcute"}""",allergens = "egg")))
        assertTrue(SichuPlanner.legalRecipes(input).none { r -> r.ingredients.any { ing -> listOf("牛","猪","虾","蛋").any { it in ing.name } } })
    }
    @Test fun halalDoesNotBlockChickenOrCookingWine() {
        val constraints = MealConstraints(SichuProfile(restrictions = "halal"),UserProfile(),emptyList())
        assertNull(constraints.violation("香煎鸡胸",listOf("鸡胸肉","料酒")))
        assertNotNull(constraints.violation("啤酒鸭",listOf("鸭肉")))
    }
    @Test fun variantsAndNonDishesNeverRepeat() {
        val p = SichuPlanner.plan(input().copy(meals = listOf("午餐","晚餐")))
        assertEquals(6,p.dishes.size)
        assertEquals(6,p.dishes.map { it.versionGroup }.distinct().size)
        assertFalse(p.dishes.any { it.recipeId == 16L })
    }
    @Test fun explorationAndReplacement() {
        val base = input().copy(favorites = setOf(2,5,8),exploreRatio = 0.0)
        val safe = SichuPlanner.plan(base)
        assertEquals(setOf(2L,5L,8L),safe.dishes.map { it.recipeId }.toSet())
        assertTrue(SichuPlanner.plan(base.copy(exploreRatio = 1.0)).dishes.none { it.recipeId in base.favorites })
        val next = SichuPlanner.replace(base,safe,0,0)
        assertNotEquals(safe.dishes[0],next.dishes[0]); assertEquals(safe.dishes.drop(1),next.dishes.drop(1))
    }
    @Test fun locksSurviveBatchAndCannotBypassHardLimits() {
        val base = input(); val first = SichuPlanner.plan(base)
        val locked = mapOf((0 to 0) to first.dishes[0])
        val next = SichuPlanner.plan(base.copy(excludeIds = first.dishes.drop(1).map { it.recipeId }.toSet()),locked)
        assertEquals(first.dishes[0],next.dishes[0])
        assertThrows(IllegalArgumentException::class.java) { SichuPlanner.plan(base.copy(profile = SichuProfile(restrictions = "halal")),locked) }
    }
    @Test fun customCountsOneBowlAndNoSolution() {
        val input = input().copy(style = "custom",counts = DishCounts(2,1,0))
        assertEquals(listOf("main","main","veg"),SichuPlanner.plan(input).dishes.map { it.slot })
        assertEquals("core",SichuPlanner.plan(input.copy(style = "oneBowl")).dishes.first().slot)
        assertThrows(IllegalArgumentException::class.java) { SichuPlanner.plan(input.copy(counts = DishCounts(0,0,0))) }
        assertThrows(IllegalArgumentException::class.java) { SichuPlanner.plan(input.copy(recipes = emptyList())) }
    }
    @Test fun validationRejectsUnknownIdDuplicateAndWrongMeal() {
        val input = input(); val plan = SichuPlanner.plan(input)
        assertThrows(IllegalArgumentException::class.java) { SichuPlanner.validate(plan.copy(meals = listOf(plan.meals[0].copy(title = "晚餐"))),input) }
        assertThrows(IllegalArgumentException::class.java) { SichuPlanner.validate(plan.copy(meals = listOf(plan.meals[0].copy(dishes = plan.dishes + plan.dishes[0]))),input) }
        assertThrows(IllegalArgumentException::class.java) { SichuPlanner.validate(plan.copy(meals = listOf(plan.meals[0].copy(dishes = plan.dishes.map { it.copy(recipeId = 999) }))),input) }
    }
    @Test fun energyMatchesGoFixturesAndCustomTarget() {
        val male = NutritionService.energy(SichuProfile(heightCm = 175,weightKg = 70,age = 30,sex = "male",activityLevel = "moderate"))
        assertEquals(Energy(1649,2556,2556,84,78,380),male)
        val female = NutritionService.energy(SichuProfile(heightCm = 160,weightKg = 55,age = 28,sex = "female",activityLevel = "sedentary",nutritionGoal = "fatLoss"))
        assertEquals(Energy(1249,1499,1274,88,35,152),female)
        assertEquals(0,NutritionService.energy(SichuProfile()).targetKcal)
        assertEquals(1800,NutritionService.energy(SichuProfile(heightCm = 175,weightKg = 70,age = 30,calorieTarget = 1800)).targetKcal)
        assertTrue(NutritionService.energy(SichuProfile(heightCm = 140,weightKg = 40,age = 90,sex = "female",nutritionGoal = "fatLoss")).targetKcal >= 1200)
    }
    @Test fun intakeUsesSevenLocalDatesAndLatestFocusAndAliases() {
        val date = LocalDate.of(2026,11,5); val zone = ZoneId.of("Asia/Shanghai")
        val recipe = Recipe(id = 1,name = "蒜",baseServings = 1,ingredients = listOf(Ingredient("大蒜",grams = 10.0),Ingredient("蒜",grams = 20.0)))
        val records = listOf(Record(recipeId = 1,completedAt = Instant.parse("2026-11-03T17:00:00Z").epochSecond),Record(recipeId = 999,completedAt = Instant.parse("2026-10-01T00:00:00Z").epochSecond))
        val report = NutritionService.analyze(records,mapOf(1L to recipe),catalog,date,zone)
        assertEquals(7,report.days.size); assertEquals(0,report.today.dishes); assertEquals(date.minusDays(1),report.focus)
        assertEquals(1,report.topKcal.size); assertEquals(catalog.canonical("蒜"),report.topKcal.single().name)
        assertEquals(30.0,report.topKcal.single().grams,0.0)
    }
    @Test fun reviewCrossYearLeapDayStreakAndDeletedRecipe() {
        val zone = ZoneId.of("UTC")
        fun rec(date: String,id: Long = 1) = Record(recipeId = id,completedAt = Instant.parse("${date}T12:00:00Z").epochSecond)
        val records = listOf(rec("2025-12-31"),rec("2026-01-01"),rec("2026-01-02"),rec("2026-01-02",999))
        assertEquals(3,ReviewService.streak(records,LocalDate.of(2026,1,3),zone))
        val stats = ReviewService.build(records,mapOf(1L to recipes.first()),2026,zone)
        assertEquals(3,stats.dishes); assertEquals(2,stats.days); assertEquals(2,stats.longestStreak); assertEquals(3,stats.months.first())
        assertTrue(stats.top.any { it.name == "已删除的菜式" })
        assertEquals(listOf(2026,2025),ReviewService.years(records,zone))
        assertEquals(2,ReviewService.streak(listOf(rec("2024-02-28"),rec("2024-02-29")),LocalDate.of(2024,2,29),zone))
    }
    @Test fun aiRetriesOnlyInvalidResultsAndUsesSameValidator() = runBlocking {
        val request = input()
        var calls = 0
        val valid = SichuPlanner.plan(request)
        val wire = Json.encodeToString(MealPlan.serializer(),valid)
        val result = DeepSeekClient.generateValidated(request,"rules") { messages -> calls++; if(calls == 1) "bad" else { assertEquals(4,messages.size); wire } }
        assertEquals(2,calls); assertEquals(valid,result)
        calls = 0
        try { DeepSeekClient.generateValidated(request,"rules") { calls++; "bad" }; fail() } catch (_: IllegalArgumentException) {}
        assertEquals(2,calls)
    }
    @Test fun aiCancellationAndNetworkFailureAreNotRetried() = runBlocking {
        var calls = 0
        try { DeepSeekClient.generateValidated(input(),"rules") { calls++; throw CancellationException() }; fail() } catch (_: CancellationException) {}
        assertEquals(1,calls)
        calls = 0
        try { DeepSeekClient.generateValidated(input(),"rules") { calls++; throw java.io.IOException("offline") }; fail() } catch (_: java.io.IOException) {}
        assertEquals(1,calls)
    }
    @Test fun aiParsesFencesAndDecimalWireValues() {
        val parsed = DeepSeekClient.parse("""prefix ```json {"meals":[{"title":"午餐","dishes":[{"recipeId":1,"name":"菜","kcal":123.9,"durationMinutes":20.5,"proteinG":null}]}]} ```""")
        assertEquals(123,parsed.dishes.single().kcal); assertEquals(20,parsed.dishes.single().durationMinutes)
    }
}
