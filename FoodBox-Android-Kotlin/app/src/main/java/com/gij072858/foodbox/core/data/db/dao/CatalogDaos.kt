package com.gij072858.foodbox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.gij072858.foodbox.core.data.db.entity.AppMetaEntity
import com.gij072858.foodbox.core.data.db.entity.ItemEntity
import com.gij072858.foodbox.core.data.db.entity.RecipeEntity
import com.gij072858.foodbox.core.data.db.entity.StepEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppMetaDao {
    @Query("SELECT value FROM app_meta WHERE key = :key")
    suspend fun get(key: String): String?

    @Query("SELECT value FROM app_meta WHERE key = :key")
    fun observe(key: String): Flow<String?>

    @Upsert
    suspend fun set(row: AppMetaEntity)

    @Query("DELETE FROM app_meta WHERE key = :key")
    suspend fun delete(key: String)
}

@Dao
interface ItemDao {
    @Query("SELECT * FROM items ORDER BY id")
    fun observeAll(): Flow<List<ItemEntity>>

    /** 对照 items.go ListItems：在用在前，临期近的在前，再按名称 */
    @Query(
        "SELECT * FROM items ORDER BY is_depleted, " +
            "CASE WHEN expire_at IS NULL THEN 1 ELSE 0 END, expire_at, name",
    )
    fun observeOrdered(): Flow<List<ItemEntity>>

    @Query(
        "SELECT * FROM items ORDER BY is_depleted, " +
            "CASE WHEN expire_at IS NULL THEN 1 ELSE 0 END, expire_at, name",
    )
    suspend fun listOrdered(): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun get(id: Long): ItemEntity?

    @Insert
    suspend fun insert(row: ItemEntity): Long

    @Insert
    suspend fun insertAll(rows: List<ItemEntity>): List<Long>

    @Update
    suspend fun update(row: ItemEntity)

    @Delete
    suspend fun delete(row: ItemEntity)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE items SET is_depleted = :depleted, updated_at = :now WHERE id = :id")
    suspend fun setDepleted(id: Long, depleted: Boolean, now: Long)

    @Query("SELECT COUNT(*) FROM items")
    suspend fun count(): Int
}

/** 一道菜与它的全部步骤；Room 在一个事务里读两表，并同时监听两表 */
data class RecipeWithSteps(
    @Embedded val recipe: RecipeEntity,
    @Relation(parentColumn = "id", entityColumn = "recipe_id")
    val steps: List<StepEntity>,
)

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipes ORDER BY id LIMIT :limit")
    fun observeFirst(limit: Int): Flow<List<RecipeEntity>>

    @Transaction
    @Query("SELECT * FROM recipes ORDER BY id")
    fun observeAllWithSteps(): Flow<List<RecipeWithSteps>>

    @Query("SELECT * FROM recipes WHERE id = :id")
    suspend fun get(id: Long): RecipeEntity?

    // Upsert 走 update 分支，不触发 steps / schedule_items 的级联删除
    @Upsert
    suspend fun upsert(rows: List<RecipeEntity>)

    @Insert
    suspend fun insert(row: RecipeEntity)

    @Update
    suspend fun update(row: RecipeEntity): Int

    @Delete
    suspend fun delete(row: RecipeEntity)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT COALESCE(MAX(id), 0) FROM recipes")
    suspend fun maxId(): Long

    @Query("SELECT COUNT(*) FROM recipes")
    suspend fun count(): Int

    @Query("SELECT * FROM steps WHERE recipe_id = :recipeId ORDER BY order_index, id")
    suspend fun steps(recipeId: Long): List<StepEntity>

    @Insert
    suspend fun insertSteps(rows: List<StepEntity>)

    @Query("DELETE FROM steps WHERE recipe_id = :recipeId")
    suspend fun deleteSteps(recipeId: Long)

    @Query("DELETE FROM steps WHERE recipe_id BETWEEN :from AND :to")
    suspend fun deleteStepsBetween(from: Long, to: Long)

    @Query("SELECT COUNT(*) FROM steps")
    suspend fun countSteps(): Int
}
