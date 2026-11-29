package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 建表结果逐项对照 FoodBox-Go migrations.go v1+v2+v3 */
@RunWith(RobolectricTestRunner::class)
class SchemaTest {
    private lateinit var db: FoodBoxDatabase

    @Before
    fun open() {
        db = FoodBoxDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
    }

    @After
    fun close() = db.close()

    private fun names(type: String): Set<String> {
        val out = mutableSetOf<String>()
        db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type = ?", arrayOf(type)).use { c ->
            while (c.moveToNext()) out += c.getString(0)
        }
        return out
    }

    /** 列名 -> 默认值文本 */
    private fun defaults(table: String): Map<String, String?> {
        val out = mutableMapOf<String, String?>()
        db.openHelper.readableDatabase.query("PRAGMA table_info(`$table`)").use { c ->
            while (c.moveToNext()) out[c.getString(1)] = if (c.isNull(4)) null else c.getString(4)
        }
        return out
    }

    @Test
    fun elevenTables() {
        val expected = setOf(
            "app_meta", "items", "recipes", "steps", "schedule_items", "records",
            "profiles", "user_profiles", "sichu_profiles", "member_profiles", "cook_journal",
        )
        val tables = names("table")
        assertTrue("缺表：${expected - tables}", tables.containsAll(expected))
    }

    @Test
    fun tenIndexes() {
        val expected = setOf(
            "idx_items_name", "idx_items_category",
            "idx_recipes_name", "idx_recipes_region", "idx_recipes_main_category", "idx_recipes_cuisine",
            "idx_steps_recipe", "idx_records_completed_at",
            "schedule_items_recipe_unique", "cook_journal_date_unique",
        )
        val indexes = names("index")
        assertTrue("缺索引：${expected - indexes}", indexes.containsAll(expected))
        assertTrue(isUnique("schedule_items", "schedule_items_recipe_unique"))
        assertTrue(isUnique("cook_journal", "cook_journal_date_unique"))
    }

    private fun isUnique(table: String, index: String): Boolean {
        db.openHelper.readableDatabase.query("PRAGMA index_list(`$table`)").use { c ->
            while (c.moveToNext()) if (c.getString(1) == index) return c.getInt(2) == 1
        }
        return false
    }

    @Test
    fun columnCounts() {
        val expected = mapOf(
            "app_meta" to 2, "items" to 24, "recipes" to 24, "steps" to 11,
            "schedule_items" to 7, "records" to 6, "profiles" to 10, "user_profiles" to 14,
            "sichu_profiles" to 21, "member_profiles" to 20, "cook_journal" to 7,
        )
        for ((table, n) in expected) assertEquals(table, n, defaults(table).size)
    }

    @Test
    fun columnDefaults() {
        val recipes = defaults("recipes")
        assertEquals("'easy'", recipes["difficulty"])
        assertEquals("2", recipes["base_servings"])
        assertEquals("'[]'", recipes["season_months"])
        assertEquals("'official'", recipes["source"])
        assertEquals("'accepted'", recipes["review_status"])
        assertEquals("1", recipes["is_dish"])
        assertTrue(recipes["created_at"].orEmpty().contains("strftime('%s','now')"))

        val items = defaults("items")
        assertEquals("'未分类'", items["category"])
        assertEquals("'ingredient'", items["kind"])
        assertEquals("'granular'", items["quantity_mode"])
        assertEquals("'fridge'", items["storage_location"])

        assertEquals("'none'", defaults("steps")["safety_tag"])
        assertEquals("''", defaults("schedule_items")["meal"])
        assertEquals("'pending'", defaults("schedule_items")["status"])
        assertEquals("0.3", defaults("sichu_profiles")["explore_ratio"])
        assertEquals("'{\"adult\":1,\"kid\":0,\"elder\":0}'", defaults("user_profiles")["household_mix"])
        assertEquals("'vibrate'", defaults("profiles")["reminder_mode"])
        assertEquals("'食匣用户'", defaults("profiles")["nickname"])
    }

    @Test
    fun seedRowsOnCreate() = runBlocking {
        assertEquals("食匣用户", db.profiles().observeProfile().first()?.nickname)
        val self = db.members().self()
        assertEquals("本人", self?.name)
        assertEquals("adult", self?.role)
        assertTrue(self?.isSelf == true)
    }
}
