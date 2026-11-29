package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.ShoppingLine
import com.gij072858.foodbox.core.domain.ScheduleItem
import com.gij072858.foodbox.core.service.catalog.CatalogIndex
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.pantry.DAY_SECONDS
import com.gij072858.foodbox.core.service.pantry.PantryFilter
import com.gij072858.foodbox.core.service.pantry.PantryOps
import com.gij072858.foodbox.core.service.pantry.PantryRules
import com.gij072858.foodbox.core.service.pantry.ShoppingRules
import com.gij072858.foodbox.core.service.pantry.ShoppingSource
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
class PantryRepositoryTest {
    private lateinit var db: FoodBoxDatabase
    private lateinit var repo: RoomFoodBoxRepository
    private lateinit var ops: PantryOps
    private lateinit var catalog: CatalogIndex
    private lateinit var matcher: MatcherService
    private var now = 1_800_000_000L

    @Before
    fun open() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = FoodBoxDatabase.inMemory(context)
        repo = RoomFoodBoxRepository(db) { now }
        val assets = AndroidAssetSource(context.assets)
        catalog = CatalogIndex.load(assets)
        matcher = MatcherService.load(assets)
        ops = PantryOps(repo, catalog) { now }
    }

    @After
    fun close() = db.close()

    @Test
    fun addFromCatalogUsesDefaults() = runBlocking {
        val fi = catalog.byName("番茄")!!
        assertEquals(PantryOps.AddResult.Added, ops.addFromCatalog(fi))
        val it = repo.items().single()
        assertEquals("番茄", it.name)
        assertEquals(GranularLevel.Plenty, it.granularLevel)
        assertEquals(now, it.storedAt)
        assertEquals(now + fi.shelfLifeDays!! * DAY_SECONDS, it.expireAt)
        assertFalse("目录入库不算自建", it.isCustom)
        // 再加一次：已在库
        assertEquals(PantryOps.AddResult.AlreadyOwned, ops.addFromCatalog(fi))
        assertEquals(1, repo.items().size)
    }

    @Test
    fun addFromCatalogRestoresDepletedRowOfSameName() = runBlocking {
        val fi = catalog.byName("鸡蛋")!!
        ops.addFromCatalog(fi)
        val id = repo.items().single().id
        repo.setItemDepleted(id, true)
        assertEquals(PantryOps.AddResult.Restored, ops.addFromCatalog(fi))
        val items = repo.items()
        assertEquals(1, items.size)
        assertFalse(items.single().isDepleted)
    }

    @Test
    fun starterPackSkipsOwnedAndOptionalNeedsToggle() = runBlocking {
        val pack = catalog.packs.first()
        val firstCore = catalog.byName(pack.core.first())!!
        ops.addFromCatalog(firstCore)

        val added = ops.addPack(pack, includeOptional = false, picks = emptySet())
        val names = repo.items().map { it.name }.toSet()
        val expectedCore = pack.core.filter { catalog.byName(it) != null }.toSet()
        assertEquals(expectedCore.size - 1, added)
        assertEquals(expectedCore, names)
        assertTrue(repo.items().all { it.granularLevel == GranularLevel.Plenty })
        assertTrue(pack.optional.none { it in names && it !in expectedCore })

        // 再导一次：全都在库
        assertEquals(0, ops.addPack(pack, includeOptional = false, picks = emptySet()))

        val opt = pack.optional.first { catalog.byName(it) != null && it !in expectedCore }
        assertEquals(1, ops.addPack(pack, includeOptional = true, picks = setOf(opt)))
        assertTrue(repo.items().any { it.name == opt })
    }

    @Test
    fun itemsAreOrderedLikeDesktop() = runBlocking {
        repo.createItem(Item(name = "乙", expireAt = now + 5 * DAY_SECONDS))
        repo.createItem(Item(name = "甲", expireAt = null))
        repo.createItem(Item(name = "丙", expireAt = now + 1 * DAY_SECONDS))
        val depletedId = repo.createItem(Item(name = "丁", expireAt = now))
        repo.setItemDepleted(depletedId, true)
        repo.createItem(Item(name = "戊", expireAt = null))
        // is_depleted, expire_at IS NULL, expire_at, name；name 按 SQLite 二进制码点比较，戊 U+620A 在 甲 U+7532 之前
        assertEquals(listOf("丙", "乙", "戊", "甲", "丁"), repo.items().map { it.name })
        assertEquals(repo.items().map { it.name }, repo.observeItems().first().map { it.name })
    }

    @Test
    fun depleteRestoreRemove() = runBlocking {
        val id = repo.createItem(Item(name = "青椒"))
        repo.setItemDepleted(id, true)
        assertTrue(repo.items().single().isDepleted)
        repo.setItemDepleted(id, false)
        assertFalse(repo.items().single().isDepleted)
        repo.deleteItem(id)
        assertTrue(repo.items().isEmpty())
    }

    @Test
    fun reconcileStillHasDoesNotWrite() = runBlocking {
        val id = repo.createItem(Item(name = "土豆"))
        val before = db.items().get(id)!!.updatedAt
        now += 100
        ops.reconcile(id, stillHas = true)
        assertEquals(before, db.items().get(id)!!.updatedAt)
        ops.reconcile(id, stillHas = false)
        assertTrue(repo.items().single().isDepleted)
    }

    @Test
    fun quickEditRecomputesExpiryWhenShelfChanges() = runBlocking {
        repo.createItem(Item(name = "牛奶", storedAt = now, shelfLifeDays = 3, expireAt = now + 3 * DAY_SECONDS))
        val item = repo.items().single()
        val edited = PantryRules.applyQuickEdit(item, precise = true, quantity = 2.0, unit = "盒",
            level = GranularLevel.Unset, shelfDays = 7, nowSec = now)
        repo.updateItem(edited)
        val got = repo.items().single()
        assertEquals(7, got.shelfLifeDays)
        assertEquals(now + 7 * DAY_SECONDS, got.expireAt)
        assertEquals(2.0, got.quantity!!, 0.0)
        assertEquals("盒", got.unit)
    }

    @Test
    fun inventoryDatesRecomputeExpiryAndSurviveQuantityEdits() = runBlocking {
        val id = repo.createItem(Item(name = "番茄", storedAt = now, shelfLifeDays = 3, expireAt = now + 3 * DAY_SECONDS))
        val earlier = now - DAY_SECONDS
        repo.editItem(id) { PantryRules.applyStorageDates(it, earlier, 5) }
        repo.editItem(id) { it.copy(quantityMode = QuantityMode.Precise, quantity = 2.0) }
        val edited = repo.items().single()
        assertEquals(earlier, edited.storedAt)
        assertEquals(5, edited.shelfLifeDays)
        assertEquals(earlier + 5 * DAY_SECONDS, edited.expireAt)
        assertEquals(2.0, edited.quantity!!, 0.0)

        repo.editItem(id) { PantryRules.applyStorageDates(it, earlier, null) }
        val cleared = repo.items().single()
        assertEquals(earlier, cleared.storedAt)
        assertNull(cleared.shelfLifeDays)
        assertNull(cleared.expireAt)
        assertEquals(2.0, cleared.quantity!!, 0.0)
    }

    @Test
    fun filterSegments() = runBlocking {
        repo.createItem(Item(name = "快坏", expireAt = now + DAY_SECONDS))
        repo.createItem(Item(name = "很多", granularLevel = GranularLevel.Plenty))
        val gone = repo.createItem(Item(name = "没了"))
        repo.setItemDepleted(gone, true)
        val items = repo.items()
        assertEquals(3, PantryRules.filter(items, PantryFilter.All, "", now).size)
        assertEquals(listOf("快坏", "很多"), PantryRules.filter(items, PantryFilter.InUse, "", now).map { it.name })
        assertEquals(listOf("快坏"), PantryRules.filter(items, PantryFilter.Expiring, "", now).map { it.name })
        assertEquals(listOf("没了"), PantryRules.filter(items, PantryFilter.Depleted, "", now).map { it.name })
        assertEquals(listOf("很多"), PantryRules.filter(items, PantryFilter.All, "很", now).map { it.name })
    }

    @Test
    fun expirySegmentsSeparatePastDatesFromUpcomingDatesAndLowStock() {
        val dueSoon = Item(name = "临期", expireAt = now + DAY_SECONDS)
        val expired = Item(name = "刚过期", expireAt = now - 1)
        val lowStock = Item(name = "快没了", granularLevel = GranularLevel.Low)
        val used = Item(name = "已用完", expireAt = now - DAY_SECONDS, isDepleted = true)
        val items = listOf(dueSoon, expired, lowStock, used)
        assertEquals(listOf(dueSoon), PantryRules.filter(items, PantryFilter.Expiring, "", now))
        assertEquals(listOf(expired), PantryRules.filter(items, PantryFilter.Expired, "", now))
        assertEquals("已过期", PantryRules.expiryLabel(expired, now, showDate = true))
    }

    @Test
    fun shoppingDerivesWithAliasesAndNoDuplicates() = runBlocking {
        // 西红柿在库 = 番茄在库；鸡蛋已用完
        repo.createItem(Item(name = "西红柿"))
        val egg = repo.createItem(Item(name = "鸡蛋"))
        repo.setItemDepleted(egg, true)
        val rec = Recipe(
            id = 7, name = "番茄炒蛋",
            ingredients = listOf(
                Ingredient(name = "番茄", amount = 2.0, unit = "个", required = true),
                Ingredient(name = "鸡蛋", amount = 3.0, unit = "个", required = true),
                Ingredient(name = "青椒", amount = 1.0, unit = "个", required = true),
                Ingredient(name = "盐", amount = 1.0, required = true, seasoning = true),
            ),
        )
        val schedule = listOf(com.gij072858.foodbox.core.domain.ScheduleItem(recipeId = 7))
        val extras = listOf(ShoppingLine("青椒", 1.0, "个", "", false, false, false))
        val rows = ShoppingRules.derive(repo.items(), extras, schedule, mapOf(7L to rec), matcher)
        assertEquals(listOf("鸡蛋", "青椒", "青椒"), rows.map { it.line.name })
        assertEquals(listOf("", "", null), rows.map { it.meal })
        assertEquals(listOf(ShoppingSource.Schedule, ShoppingSource.Schedule, ShoppingSource.Manual), rows.map { it.source })
        assertEquals(3.0, rows[0].line.needed, 0.0)
        assertEquals(1.0, rows[1].line.needed, 0.0)
    }

    @Test
    fun shoppingExtrasPersist() = runBlocking {
        assertTrue(repo.observeShoppingExtras().first().isEmpty())
        val lines = listOf(ShoppingLine("葱", 1.0, "根", "葱油面", false, false, false))
        repo.setShoppingExtras(lines)
        val got = repo.observeShoppingExtras().first()
        assertEquals(1, got.size)
        assertEquals("葱", got[0].name)
        assertEquals("葱油面", got[0].recipe)
        assertEquals(1.0, got[0].needed, 0.0)
        // 新的仓库实例读同一个库，进程被杀后仍在
        val again = RoomFoodBoxRepository(db).observeShoppingExtras().first()
        assertEquals("葱", again.single().name)
    }

    @Test
    fun prepAddedMissingIsNotCountedTwice() {
        val recipe = Recipe(id = 7, name = "番茄炒蛋", ingredients = listOf(
            Ingredient(name = "青椒", amount = 1.0, unit = "个", required = true)))
        val extras = listOf(ShoppingLine("青椒", 2.0, "个", ShoppingRules.PREP_MARKER,
            false, false, false))
        val rows = ShoppingRules.derive(emptyList(), extras,
            listOf(com.gij072858.foodbox.core.domain.ScheduleItem(recipeId = 7)),
            mapOf(7L to recipe), matcher)
        assertEquals(1, rows.size)
        assertEquals(1.0, rows.single().line.needed, 0.0)
        assertEquals(ShoppingSource.Schedule, rows.single().source)
    }

    @Test fun stockIsAllocatedOnceInMealOrderAndBuyingUpdatesQuantity() = runBlocking {
        val chicken = Item(name = "鸡肉", quantityMode = QuantityMode.Precise, quantity = 0.4, unit = "kg")
        val stock = repo.createItem(chicken)
        val lunchId = repo.createRecipe(Recipe(name = "午餐菜", baseServings = 2,
            ingredients = listOf(Ingredient("鸡肉", 150.0, "克", required = true))))
        val dinnerId = repo.createRecipe(Recipe(name = "晚餐菜", baseServings = 2,
            ingredients = listOf(Ingredient("鸡肉", 300.0, "g", required = true))))
        repo.addScheduleItem(dinnerId, 2, "晚餐")
        repo.addScheduleItem(lunchId, 4, "午餐")
        val recipes = listOf(lunchId, dinnerId).mapNotNull { repo.recipe(it) }.associateBy { it.id }
        suspend fun shopping() = ShoppingRules.derive(repo.items(), emptyList(), repo.scheduleItems(), recipes, matcher)
        val missing = shopping().single()
        assertEquals("晚餐", missing.meal)
        assertEquals(200.0, missing.line.needed, 0.0001)
        ops.markBought(missing, matcher)
        ops.markBought(missing, matcher)
        assertEquals(stock, repo.items().single().id)
        assertEquals(0.6, repo.items().single().quantity!!, 0.0001)
        assertTrue(shopping().isEmpty())
    }

    @Test fun incompatibleUnitsStaySeparate() {
        val recipe = Recipe(id = 27, name = "晚餐菜", baseServings = 2, ingredients = listOf(
            Ingredient("牛奶", 200.0, "ml", required = true),
            Ingredient("牛奶", 1.0, "盒", required = true),
        ))
        val rows = ShoppingRules.derive(listOf(Item(name = "牛奶", quantityMode = QuantityMode.Precise,
            quantity = 1.0, unit = "盒")), emptyList(), listOf(ScheduleItem(recipeId = 27, meal = "晚餐")),
            mapOf(27L to recipe), matcher)
        assertEquals("ml", rows.single().line.unit)
        assertEquals(200.0, rows.single().line.needed, 0.0)
    }

    @Test
    fun markBoughtRestoresAddsOrDrops() = runBlocking {
        val egg = repo.createItem(Item(name = "鸡蛋"))
        repo.setItemDepleted(egg, true)
        repo.setShoppingExtras(
            listOf(
                ShoppingLine("番茄", 1.0, "个", "", false, false, false),
                ShoppingLine("表里没有的东西", 1.0, "", "", false, false, false),
            ),
        )
        val rows = ShoppingRules.derive(repo.items(), repo.observeShoppingExtras().first(), emptyList(), emptyMap(), matcher)
        for (r in rows) ops.markBought(r)
        val items = repo.items()
        assertFalse(items.first { it.name == "鸡蛋" }.isDepleted)
        assertTrue(items.any { it.name == "番茄" })
        assertNull(items.firstOrNull { it.name == "表里没有的东西" })
        assertTrue(repo.observeShoppingExtras().first().isEmpty())
    }
}
