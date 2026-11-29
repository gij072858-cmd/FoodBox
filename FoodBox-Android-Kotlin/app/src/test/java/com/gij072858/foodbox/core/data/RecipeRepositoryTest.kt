package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.db.entity.RecordEntity
import com.gij072858.foodbox.core.data.seed.SeedImporter
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.RecipeSource
import com.gij072858.foodbox.core.domain.Step
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecipeRepositoryTest {
    private lateinit var db: FoodBoxDatabase
    private lateinit var repo: RoomFoodBoxRepository
    private val now = 1_800_000_000L

    @Before
    fun open() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = FoodBoxDatabase.inMemory(context)
        repo = RoomFoodBoxRepository(db) { now }
    }

    @After
    fun close() = db.close()

    private fun dish(name: String, vararg steps: String) = Recipe(
        name = name,
        cuisine = "家常菜",
        region = "粤菜",
        mainCategory = "蔬菜",
        durationMinutes = 15.0,
        baseServings = 2,
        seasonMonths = listOf(3, 4, 5),
        ingredients = listOf(Ingredient(name = "番茄", amount = 2.0, unit = "个", required = true)),
        source = RecipeSource("bilibili", "作者", "https://www.bilibili.com/video/BV1GJ411x7h7"),
        steps = steps.map { Step(instruction = it, resources = listOf("stove")) },
    )

    @Test
    fun createUsesMaxIdPlusOne() = runBlocking {
        assertEquals(1L, repo.createRecipe(dish("甲", "切")))
        assertEquals(2L, repo.createRecipe(dish("乙")))
        repo.deleteRecipe(1)
        // max(id)+1，删掉的 1 不复用
        assertEquals(3L, repo.createRecipe(dish("丙")))
        val got = repo.recipe(1)
        assertNull(got)
        val c = repo.recipe(3)!!
        assertEquals("丙", c.name)
        assertEquals(listOf(3, 4, 5), c.seasonMonths)
        assertEquals("bilibili", c.source!!.platform)
    }

    @Test
    fun createAfterSeedContinuesFromLastSeedId() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val summary = SeedImporter(db, AndroidAssetSource(context.assets), Dispatchers.Unconfined).run()
        assertEquals(summary.recipes.toLong() + 1, repo.createRecipe(dish("新菜")))
        assertEquals(summary.recipes, repo.observeRecipesFull().first().size - 1)
    }

    @Test
    fun updateRewritesStepsInOrder() = runBlocking {
        val id = repo.createRecipe(dish("番茄炒蛋", "打蛋", "炒蛋", "出锅"))
        val first = repo.recipe(id)!!
        assertEquals(listOf(1, 2, 3), first.steps.map { it.orderIndex })

        repo.updateRecipe(first.copy(name = "番茄炒蛋（改）", steps = listOf(Step(instruction = "只剩一步"))))
        val got = repo.recipe(id)!!
        assertEquals("番茄炒蛋（改）", got.name)
        assertEquals(listOf("只剩一步"), got.steps.map { it.instruction })
        assertEquals(listOf(1), got.steps.map { it.orderIndex })
        assertEquals("none", got.steps.single().safetyTag)

        // 只改菜式不动步骤
        repo.updateRecipe(got.copy(intro = "简介", steps = emptyList()), replaceSteps = false)
        assertEquals(1, repo.recipe(id)!!.steps.size)
        assertEquals("简介", repo.recipe(id)!!.intro)
    }

    @Test
    fun updateMissingRecipeFails() = runBlocking {
        try {
            repo.updateRecipe(dish("不存在").copy(id = 99))
            throw AssertionError("update of a missing recipe should fail")
        } catch (_: NoSuchElementException) {
        }
    }

    @Test
    fun deleteCascadesStepsAndScheduleButKeepsRecords() = runBlocking {
        val id = repo.createRecipe(dish("要删的", "一", "二"))
        assertTrue(repo.addScheduleItem(id))
        db.records().insert(listOf(RecordEntity(recipeId = id, completedAt = now, xpGained = 10)))

        repo.deleteRecipe(id)
        assertNull(repo.recipe(id))
        assertEquals(0, repo.stepCount())
        assertTrue(repo.observeSchedule().first().isEmpty())
        assertEquals(1, db.records().count())
    }

    @Test
    fun scheduleDedupes() = runBlocking {
        val id = repo.createRecipe(dish("掌序菜"))
        assertTrue(repo.addScheduleItem(id))
        assertFalse(repo.addScheduleItem(id))
        val rows = repo.observeSchedule().first()
        assertEquals(1, rows.size)
        assertEquals(2, rows.single().servings)
        assertEquals(1, repo.observeQueueCount().first())
        repo.removeScheduleItem(id)
        assertTrue(repo.observeSchedule().first().isEmpty())
    }

    @Test
    fun favoritesRoundTrip() = runBlocking {
        assertTrue(repo.observeProfile().first().favoriteRecipes.isEmpty())
        repo.setFavoriteRecipeIds(listOf(3, 1, 2))
        assertEquals(listOf(3L, 1L, 2L), repo.observeProfile().first().favoriteRecipes)
        repo.setFavoriteRecipeIds(emptyList())
        assertTrue(repo.observeProfile().first().favoriteRecipes.isEmpty())
        // 只写收藏列，昵称保持默认
        assertEquals("食匣用户", repo.observeProfile().first().nickname)
    }

    @Test
    fun observeRecipesFullCarriesSteps() = runBlocking {
        val a = repo.createRecipe(dish("甲", "一", "二"))
        val b = repo.createRecipe(dish("乙"))
        val all = repo.observeRecipesFull().first()
        assertEquals(listOf(a, b), all.map { it.id })
        assertEquals(listOf("一", "二"), all[0].steps.map { it.instruction })
        assertTrue(all[1].steps.isEmpty())
    }
}
