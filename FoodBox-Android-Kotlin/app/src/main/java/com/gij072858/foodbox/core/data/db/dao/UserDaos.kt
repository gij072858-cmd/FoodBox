package com.gij072858.foodbox.core.data.db.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.gij072858.foodbox.core.data.db.entity.CookJournalEntity
import com.gij072858.foodbox.core.data.db.entity.MemberProfileEntity
import com.gij072858.foodbox.core.data.db.entity.ProfileEntity
import com.gij072858.foodbox.core.data.db.entity.RecordEntity
import com.gij072858.foodbox.core.data.db.entity.ScheduleItemEntity
import com.gij072858.foodbox.core.data.db.entity.SichuProfileEntity
import com.gij072858.foodbox.core.data.db.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedule_items ORDER BY added_at, id")
    fun observeAll(): Flow<List<ScheduleItemEntity>>

    @Query("SELECT * FROM schedule_items WHERE status != 'done' ORDER BY added_at, id")
    fun observePending(): Flow<List<ScheduleItemEntity>>

    @Query("SELECT * FROM schedule_items WHERE status != 'done' ORDER BY added_at, id")
    suspend fun pending(): List<ScheduleItemEntity>

    @Query("SELECT COUNT(*) FROM schedule_items WHERE status != 'done'")
    fun observePendingCount(): Flow<Int>

    @Upsert
    suspend fun upsert(row: ScheduleItemEntity): Long

    /** 对照 schedule.go AddScheduleItem 的 ON CONFLICT(recipe_id) DO NOTHING；冲突时返回 -1 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(row: ScheduleItemEntity): Long

    @Query("SELECT * FROM schedule_items WHERE recipe_id = :recipeId")
    suspend fun byRecipe(recipeId: Long): ScheduleItemEntity?

    @Query("UPDATE schedule_items SET servings = :servings WHERE recipe_id = :recipeId")
    suspend fun setServings(recipeId: Long, servings: Int)

    @Query("DELETE FROM schedule_items WHERE recipe_id = :recipeId")
    suspend fun deleteByRecipe(recipeId: Long)

    @Query("DELETE FROM schedule_items")
    suspend fun clear()
}

@Dao
interface RecordDao {
    @Query("SELECT * FROM records ORDER BY completed_at DESC, id DESC")
    fun observeAll(): Flow<List<RecordEntity>>

    @Insert
    suspend fun insert(rows: List<RecordEntity>): List<Long>

    @Delete
    suspend fun delete(row: RecordEntity)

    @Query("SELECT COUNT(*) FROM records")
    suspend fun count(): Int
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles WHERE id = 1")
    suspend fun profile(): ProfileEntity?
    @Query("SELECT * FROM user_profiles WHERE id = 1")
    fun observeUserProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM sichu_profiles WHERE id = 1")
    fun observeBody(): Flow<SichuProfileEntity?>

    @Query("UPDATE profiles SET nickname = :name, avatar_path = :avatar WHERE id = 1")
    suspend fun editIdentity(name: String, avatar: String?)

    @Query("UPDATE profiles SET wanted_recipe_ids = :raw WHERE id = 1")
    suspend fun setWantedRecipeIds(raw: String)

    @Query("SELECT * FROM profiles WHERE id = 1")
    fun observeProfile(): Flow<ProfileEntity?>

    @Upsert
    suspend fun upsertProfile(row: ProfileEntity)

    /** 对照 profiles.go setProfileList：只写这一列，账号行不存在时先补一行 */
    @Query("INSERT OR IGNORE INTO profiles(id) VALUES(1)")
    suspend fun ensureProfile()

    @Query("UPDATE profiles SET favorite_recipe_ids = :raw WHERE id = 1")
    suspend fun setFavoriteRecipeIds(raw: String)

    @Query("SELECT * FROM user_profiles WHERE id = 1")
    suspend fun userProfile(): UserProfileEntity?

    @Upsert
    suspend fun upsertUserProfile(row: UserProfileEntity)

    @Query("UPDATE user_profiles SET stove_count = :count, updated_at = :now WHERE id = 1")
    suspend fun setStoveCount(count: Int, now: Long)

    @Query("SELECT * FROM sichu_profiles WHERE id = 1")
    suspend fun sichuProfile(): SichuProfileEntity?

    @Upsert
    suspend fun upsertSichuProfile(row: SichuProfileEntity)
}

@Dao
interface MemberDao {
    @Query("SELECT * FROM member_profiles WHERE id = :id")
    suspend fun byId(id: Long): MemberProfileEntity?
    @Query("SELECT * FROM member_profiles ORDER BY is_self DESC, id")
    fun observeAll(): Flow<List<MemberProfileEntity>>

    @Query("SELECT * FROM member_profiles WHERE is_self = 1 LIMIT 1")
    suspend fun self(): MemberProfileEntity?

    @Insert
    suspend fun insert(row: MemberProfileEntity): Long

    @Update
    suspend fun update(row: MemberProfileEntity)

    @Delete
    suspend fun delete(row: MemberProfileEntity)
}

@Dao
interface JournalDao {
    @Query("SELECT * FROM cook_journal ORDER BY date DESC")
    fun observeAll(): Flow<List<CookJournalEntity>>

    @Query("SELECT * FROM cook_journal WHERE date = :date")
    suspend fun byDate(date: String): CookJournalEntity?

    @Upsert
    suspend fun upsert(row: CookJournalEntity): Long

    @Delete
    suspend fun delete(row: CookJournalEntity)
}
