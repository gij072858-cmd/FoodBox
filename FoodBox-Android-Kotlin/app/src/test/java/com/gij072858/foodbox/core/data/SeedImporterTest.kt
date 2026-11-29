package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.seed.SeedImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SeedImporterTest {
    private lateinit var context: Context
    private lateinit var db: FoodBoxDatabase
    private lateinit var importer: SeedImporter

    @Before
    fun open() {
        context = ApplicationProvider.getApplicationContext()
        db = FoodBoxDatabase.inMemory(context)
        importer = SeedImporter(db, AndroidAssetSource(context.assets), Dispatchers.Unconfined)
    }

    @After
    fun close() = db.close()

    /** 不经导入器，直接从 JSON 现算菜数与步数 */
    private fun expectedCounts(): Pair<Int, Int> {
        val text = context.assets.open(SeedImporter.RECIPES).bufferedReader().use { it.readText() }
        val arr = Json.parseToJsonElement(text) as JsonArray
        val steps = arr.sumOf { it.jsonObject["steps"]?.jsonArray?.size ?: 0 }
        return arr.size to steps
    }

    @Test
    fun importsExactCountsAndIsIdempotent() = runBlocking {
        val (recipes, steps) = expectedCounts()
        println("recipes.json: $recipes 道菜, $steps 步")

        val first = importer.run()
        assertFalse(first.skipped)
        assertEquals(recipes, first.recipes)
        assertEquals(steps, first.steps)
        assertEquals(recipes, db.recipes().count())
        assertEquals(steps, db.recipes().countSteps())
        assertEquals("18", db.appMeta().get(SeedImporter.META_KEY))
        assertEquals(1f, importer.progress.value)
        assertTrue(first.catalogItems > 0)

        val second = importer.run()
        assertTrue(second.skipped)
        assertEquals(recipes, db.recipes().count())
        assertEquals(steps, db.recipes().countSteps())
    }

    @Test
    fun matchesDesktopNumbers() = runBlocking {
        val summary = importer.run()
        assertEquals(944, summary.recipes)
        assertEquals(6930, summary.steps)
    }

    @Test
    fun reimportAfterVersionBumpDoesNotDoubleSteps() = runBlocking {
        importer.run()
        val steps = db.recipes().countSteps()
        // 模拟旧版本种子：版本号回退后重导
        db.appMeta().set(com.gij072858.foodbox.core.data.db.entity.AppMetaEntity(SeedImporter.META_KEY, "17"))
        val again = importer.run()
        assertFalse(again.skipped)
        assertEquals(steps, db.recipes().countSteps())
    }

    @Test
    fun idsFollowFileOrderAndIsDishDefaultsTrue() = runBlocking {
        importer.run()
        val text = context.assets.open(SeedImporter.RECIPES).bufferedReader().use { it.readText() }
        val arr = Json.parseToJsonElement(text) as JsonArray
        val firstName = arr[0].jsonObject["name"].toString().trim('"')
        assertEquals(firstName, db.recipes().get(1)?.name)
        val dishes = arr.count { it.jsonObject["isDish"]?.toString() != "false" }
        val repo = RoomFoodBoxRepository(db)
        var counted = 0
        for (id in 1..arr.size.toLong()) if (repo.recipe(id)?.isDish == true) counted++
        assertEquals(dishes, counted)
    }
}
