package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.db.dao.SettleStatus
import com.gij072858.foodbox.core.data.mapper.decodeIds
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.RunSession
import com.gij072858.foodbox.core.domain.Step
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleSettlementTest {
    private lateinit var db: FoodBoxDatabase
    private lateinit var repo: RoomFoodBoxRepository
    private val matcher = MatcherService.fromJson("""{"groups":[]}""")

    @Before fun open() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = FoodBoxDatabase.inMemory(context)
        repo = RoomFoodBoxRepository(db)
    }

    @After fun close() = db.close()

    private suspend fun fixture(): Pair<Long, RunSession> {
        val recipeId = repo.createRecipe(Recipe(name = "土豆丝", baseServings = 2,
            ingredients = listOf(Ingredient("土豆", 2.0, "个", required = true))))
        val other = repo.createRecipe(Recipe(name = "汤", baseServings = 2))
        repo.addScheduleItem(recipeId, 4, "午餐")
        repo.addScheduleItem(other, 2, "晚餐")
        val stockId = repo.createItem(Item(name = "土豆", quantityMode = QuantityMode.Precise,
            quantity = 6.0, unit = "个"))
        val session = RunSession(recipeIds = listOf(recipeId), meal = "午餐", servings = mapOf(recipeId to 4),
            startedAtMs = System.currentTimeMillis() - 10_000)
        repo.saveRunSession(session)
        return stockId to session
    }

    @Test fun settlementIsAtomicAndScopedToCurrentMeal() = runBlocking {
        val (stockId, session) = fixture()
        val preview = repo.previewSettlement(session, matcher, true)
        assertEquals(4.0, preview.changes.single().before - preview.changes.single().after, 0.0001)
        assertEquals(SettleStatus.Settled, repo.settleRun(session, preview, matcher, true).status)
        assertEquals(2.0, db.items().get(stockId)!!.quantity!!, 0.0001)
        assertEquals(1, db.records().count())
        assertEquals(1, repo.scheduleItems().size)
        assertEquals("晚餐", repo.scheduleItems().single().meal)
        assertEquals(10, repo.observeProfile().first().xp)
        assertEquals(1, repo.observeProfile().first().totalMeals)
        assertEquals(1, decodeIds(db.journal().observeAll().first().single().recordIds).size)
        assertNull(repo.loadRunSession())
        assertEquals(SettleStatus.AlreadySettled, repo.settleRun(session, preview, matcher, true).status)
        assertEquals(1, db.records().count())
    }

    @Test fun dinnerStartsAndSettlesFirstWithAnIndependentRestorableTimeline() = runBlocking {
        val lunch = repo.createRecipe(Recipe(name = "午餐菜",
            steps = listOf(Step(orderIndex = 1, instruction = "午餐步骤", durationMinutes = 30.0))))
        val dinner = repo.createRecipe(Recipe(name = "晚餐菜",
            steps = listOf(Step(orderIndex = 1, instruction = "晚餐步骤", durationMinutes = 5.0))))
        assertTrue(repo.addScheduleItem(lunch, 4, "午餐"))
        assertTrue(repo.addScheduleItem(dinner, 15, "晚餐"))
        assertFalse(repo.addScheduleItem(dinner, 2, "午餐"))
        repo.setScheduleServings(dinner, 17)
        val rows = repo.scheduleItems()
        val dishes = rows.mapNotNull { repo.recipe(it.recipeId) }.associateBy { it.id }
        val session = requireNotNull(ScheduleMeals.start("晚餐", rows, dishes, 2, System.currentTimeMillis()))
        assertEquals(5, session.totalMinutes)
        assertEquals(mapOf(dinner to 17), session.servings)
        assertEquals(listOf(dinner), session.timeline?.steps?.map { it.recipeId })
        repo.saveRunSession(session)
        assertEquals(session, RoomFoodBoxRepository(db).loadRunSession())
        val preview = repo.previewSettlement(session, matcher, false)
        assertEquals(listOf(dinner), preview.recipeIds)
        assertEquals(SettleStatus.Settled, repo.settleRun(session, preview, matcher, false).status)
        assertEquals(lunch, repo.scheduleItems().single().recipeId)
        assertEquals(4, repo.scheduleItems().single().servings)
        assertEquals(1, db.records().count())
    }

    @Test fun stalePreviewRequiresAnotherConfirmation() = runBlocking {
        val (stockId, session) = fixture()
        val preview = repo.previewSettlement(session, matcher, true)
        repo.updateItem(repo.items().first { it.id == stockId }.copy(quantity = 5.0))
        val outcome = repo.settleRun(session, preview, matcher, true)
        assertEquals(SettleStatus.PreviewChanged, outcome.status)
        assertEquals(1.0, outcome.preview.changes.single().after, 0.0001)
        assertEquals(0, db.records().count())
        assertNotNull(repo.loadRunSession())
    }

    @Test fun anOldSessionCannotClearANewerSession() = runBlocking {
        val (_, old) = fixture()
        val preview = repo.previewSettlement(old, matcher, true)
        val newer = old.copy(startedAtMs = old.startedAtMs + 1_000)
        repo.saveRunSession(newer)
        assertEquals(SettleStatus.AlreadySettled, repo.settleRun(old, preview, matcher, true).status)
        assertEquals(newer, repo.loadRunSession())
        assertEquals(2, repo.scheduleItems().size)
        assertEquals(0, db.records().count())
    }

    @Test fun failedRecordInsertRollsBackStockAndQueue() = runBlocking {
        val (stockId, session) = fixture()
        val preview = repo.previewSettlement(session, matcher, true)
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_settle BEFORE INSERT ON records BEGIN SELECT RAISE(ABORT, 'injected'); END")
        try {
            repo.settleRun(session, preview, matcher, true)
            throw AssertionError("expected transaction failure")
        } catch (error: Exception) {
            assertTrue(error.message.orEmpty().contains("injected"))
        }
        assertEquals(6.0, db.items().get(stockId)!!.quantity!!, 0.0001)
        assertEquals(0, db.records().count())
        assertEquals(2, repo.scheduleItems().size)
        assertNotNull(repo.loadRunSession())
    }
}
