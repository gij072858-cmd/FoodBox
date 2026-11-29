package com.gij072858.foodbox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.gij072858.foodbox.core.data.ColumnJson
import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.data.db.entity.CookJournalEntity
import com.gij072858.foodbox.core.data.db.entity.ItemEntity
import com.gij072858.foodbox.core.data.db.entity.RecipeEntity
import com.gij072858.foodbox.core.data.db.entity.RecordEntity
import com.gij072858.foodbox.core.data.db.entity.ScheduleItemEntity
import com.gij072858.foodbox.core.data.mapper.decodeIds
import com.gij072858.foodbox.core.data.mapper.encodeIds
import com.gij072858.foodbox.core.data.mapper.toDomain
import com.gij072858.foodbox.core.data.toDomain
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.RunSession
import com.gij072858.foodbox.core.domain.SettlePreview
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.schedule.SchedulePlanner
import java.time.Instant
import java.time.ZoneId

enum class SettleStatus { Settled, PreviewChanged, AlreadySettled }
data class SettleOutcome(val status: SettleStatus, val preview: SettlePreview)

/** Room generates one transaction around this concrete method. */
@Dao
abstract class SettlementDao {
    @Query("SELECT * FROM schedule_items WHERE recipe_id IN (:ids) AND coalesce(meal, '') = :meal AND status != 'done' ORDER BY added_at, id")
    abstract suspend fun pending(ids: List<Long>, meal: String): List<ScheduleItemEntity>

    @Query("SELECT * FROM recipes WHERE id IN (:ids)")
    abstract suspend fun recipes(ids: List<Long>): List<RecipeEntity>

    @Query("SELECT * FROM items")
    abstract suspend fun items(): List<ItemEntity>

    @Query("UPDATE items SET quantity = :quantity, is_depleted = :depleted, updated_at = :now WHERE id = :id")
    abstract suspend fun updatePrecise(id: Long, quantity: Double, depleted: Boolean, now: Long)

    @Query("UPDATE items SET granular_level = :level, quantity = NULL, is_depleted = :depleted, updated_at = :now WHERE id = :id")
    abstract suspend fun updateGranular(id: Long, level: String?, depleted: Boolean, now: Long)

    @Insert
    abstract suspend fun insertRecords(rows: List<RecordEntity>): List<Long>

    @Query("SELECT * FROM cook_journal WHERE date = :date LIMIT 1")
    abstract suspend fun journal(date: String): CookJournalEntity?

    @Insert
    abstract suspend fun insertJournal(row: CookJournalEntity)

    @Update
    abstract suspend fun updateJournal(row: CookJournalEntity)

    @Query("INSERT OR IGNORE INTO profiles(id) VALUES(1)")
    abstract suspend fun ensureProfile()

    @Query("UPDATE profiles SET xp = xp + :xp, total_meals = total_meals + 1 WHERE id = 1")
    abstract suspend fun addXp(xp: Int)

    @Query("DELETE FROM schedule_items WHERE recipe_id IN (:ids) AND coalesce(meal, '') = :meal")
    abstract suspend fun deleteQueued(ids: List<Long>, meal: String)

    @Query("DELETE FROM app_meta WHERE key = 'run_session'")
    abstract suspend fun clearSession()

    @Query("SELECT value FROM app_meta WHERE key = 'run_session' LIMIT 1")
    abstract suspend fun currentSessionJson(): String?

    @Transaction
    open suspend fun settle(
        session: RunSession,
        expected: SettlePreview,
        matcher: MatcherService,
        deductPantry: Boolean,
        nowMs: Long,
    ): SettleOutcome {
        if (session.recipeIds.isEmpty()) return SettleOutcome(SettleStatus.AlreadySettled, expected)
        val active = currentSessionJson()?.let {
            runCatching { FoodBoxJson.decodeFromString(RunSession.serializer(), it) }.getOrNull()
        }
        if (active == null || active.recipeIds != session.recipeIds || active.startedAtMs != session.startedAtMs || active.meal != session.meal)
            return SettleOutcome(SettleStatus.AlreadySettled, expected)
        val queued = pending(session.recipeIds, session.meal)
        if (queued.isEmpty()) {
            clearSession()
            return SettleOutcome(SettleStatus.AlreadySettled, expected)
        }
        val ids = queued.map { it.recipeId }
        val byId = recipes(ids).associateBy { it.id }
        val recipeList = queued.mapNotNull { byId[it.recipeId]?.toDomain(emptyList()) }
        val portions = queued.associate { it.recipeId to (active.servings[it.recipeId] ?: it.servings) }
        val scaled = SchedulePlanner.scaleIngredients(recipeList, portions)
        val changes = if (deductPantry) SchedulePlanner.planDeduction(scaled, items().map { it.toDomain() }, matcher) else emptyList()
        val preview = SettlePreview(ids, ids.size, ids.size * 10, changes)
        if (preview != expected) return SettleOutcome(SettleStatus.PreviewChanged, preview)

        val now = nowMs / 1000
        for (change in changes) {
            if (change.skipped) continue
            if (change.precise) updatePrecise(change.itemId, change.after, change.depleted, now)
            else updateGranular(change.itemId, change.afterLevel.wire.ifEmpty { null }, change.depleted, now)
        }
        val seconds = session.elapsedSeconds(nowMs).toLong()
        val recordIds = insertRecords(ids.map { RecordEntity(recipeId = it, completedAt = now,
            xpGained = 10, sessionSeconds = seconds) })
        val date = Instant.ofEpochMilli(nowMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val old = journal(date)
        val joined = (decodeIds(old?.recordIds ?: "[]") + recordIds).distinct().sorted()
        if (old == null) insertJournal(CookJournalEntity(date = date, recordIds = encodeIds(joined), createdAt = now, updatedAt = now))
        else updateJournal(old.copy(recordIds = encodeIds(joined), updatedAt = now))
        ensureProfile()
        addXp(ids.size * 10)
        deleteQueued(ids, session.meal)
        clearSession()
        return SettleOutcome(SettleStatus.Settled, preview)
    }
}
