package com.gij072858.foodbox.core.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "schedule_items",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["recipe_id"], name = "schedule_items_recipe_unique", unique = true)],
)
data class ScheduleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "recipe_id") val recipeId: Long,
    @ColumnInfo(name = "added_at", defaultValue = NOW_SECONDS) val addedAt: Long = nowSeconds(),
    @ColumnInfo(defaultValue = "2") val servings: Int = 2,
    @ColumnInfo(defaultValue = "'pending'") val status: String = "pending",
    @ColumnInfo(name = "planned_for") val plannedFor: Long? = null,
    // v3
    @ColumnInfo(defaultValue = "''") val meal: String = "",
)

// 无外键：菜被删改后历史仍保留
@Entity(
    tableName = "records",
    indices = [Index(value = ["completed_at"], name = "idx_records_completed_at")],
)
data class RecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "recipe_id") val recipeId: Long,
    @ColumnInfo(name = "completed_at") val completedAt: Long,
    val note: String? = null,
    @ColumnInfo(name = "xp_gained", defaultValue = "0") val xpGained: Int = 0,
    @ColumnInfo(name = "session_seconds") val sessionSeconds: Long? = null,
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey @ColumnInfo(defaultValue = "1") val id: Long = 1,
    @ColumnInfo(defaultValue = "'食匣用户'") val nickname: String = "食匣用户",
    @ColumnInfo(name = "avatar_path") val avatarPath: String? = null,
    @ColumnInfo(name = "background_path") val backgroundPath: String? = null,
    @ColumnInfo(defaultValue = "0") val xp: Long = 0,
    @ColumnInfo(name = "total_meals", defaultValue = "0") val totalMeals: Int = 0,
    @ColumnInfo(name = "favorite_recipe_ids", defaultValue = "'[]'") val favoriteRecipeIds: String = "[]",
    @ColumnInfo(name = "cooked_recipe_ids", defaultValue = "'[]'") val cookedRecipeIds: String = "[]",
    @ColumnInfo(name = "wanted_recipe_ids", defaultValue = "'[]'") val wantedRecipeIds: String = "[]",
    @ColumnInfo(name = "reminder_mode", defaultValue = "'vibrate'") val reminderMode: String = "vibrate",
)

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey @ColumnInfo(defaultValue = "1") val id: Long = 1,
    @ColumnInfo(name = "stove_count", defaultValue = "2") val stoveCount: Int = 2,
    @ColumnInfo(defaultValue = "'{}'") val cookware: String = "{}",
    val hometown: String? = null,
    @ColumnInfo(name = "age_range") val ageRange: String? = null,
    val spicy: String? = null,
    val saltiness: String? = null,
    @ColumnInfo(defaultValue = "''") val restrictions: String = "",
    @ColumnInfo(name = "allergy_note") val allergyNote: String? = null,
    @ColumnInfo(name = "household_size", defaultValue = "1") val householdSize: Int = 1,
    @ColumnInfo(name = "household_mix", defaultValue = HOUSEHOLD_MIX_DEFAULT_SQL)
    val householdMix: String = HOUSEHOLD_MIX_DEFAULT,
    @ColumnInfo(defaultValue = "0") val onboarded: Boolean = false,
    @ColumnInfo(defaultValue = "1") val version: Int = 1,
    @ColumnInfo(name = "updated_at", defaultValue = NOW_SECONDS) val updatedAt: Long = nowSeconds(),
)

internal const val HOUSEHOLD_MIX_DEFAULT = "{\"adult\":1,\"kid\":0,\"elder\":0}"
internal const val HOUSEHOLD_MIX_DEFAULT_SQL = "'{\"adult\":1,\"kid\":0,\"elder\":0}'"

@Entity(tableName = "sichu_profiles")
data class SichuProfileEntity(
    @PrimaryKey @ColumnInfo(defaultValue = "1") val id: Long = 1,
    @ColumnInfo(name = "height_cm") val heightCm: Int? = null,
    @ColumnInfo(name = "weight_kg") val weightKg: Int? = null,
    val age: Int? = null,
    val sex: String? = null,
    @ColumnInfo(name = "activity_level") val activityLevel: String? = null,
    @ColumnInfo(name = "target_weight_kg") val targetWeightKg: Int? = null,
    @ColumnInfo(name = "body_fat_pct") val bodyFatPct: Double? = null,
    @ColumnInfo(name = "life_stage") val lifeStage: String? = null,
    val allergens: String? = null,
    @ColumnInfo(name = "health_stages") val healthStages: String? = null,
    @ColumnInfo(name = "health_tags", defaultValue = "''") val healthTags: String = "",
    @ColumnInfo(name = "health_note") val healthNote: String? = null,
    @ColumnInfo(name = "nutrition_goal") val nutritionGoal: String? = null,
    @ColumnInfo(name = "nutrition_goals") val nutritionGoals: String? = null,
    @ColumnInfo(name = "calorie_target") val calorieTarget: Int? = null,
    val restrictions: String? = null,
    @ColumnInfo(name = "allergy_note") val allergyNote: String? = null,
    @ColumnInfo(name = "explore_ratio", defaultValue = "0.3") val exploreRatio: Double = 0.3,
    @ColumnInfo(name = "target_meals") val targetMeals: String? = null,
    @ColumnInfo(name = "updated_at", defaultValue = NOW_SECONDS) val updatedAt: Long = nowSeconds(),
)

@Entity(tableName = "member_profiles")
data class MemberProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: String,
    @ColumnInfo(name = "is_self", defaultValue = "0") val isSelf: Boolean = false,
    @ColumnInfo(name = "height_cm") val heightCm: Int? = null,
    @ColumnInfo(name = "weight_kg") val weightKg: Int? = null,
    val age: Int? = null,
    val sex: String? = null,
    @ColumnInfo(name = "activity_level") val activityLevel: String? = null,
    @ColumnInfo(name = "target_weight_kg") val targetWeightKg: Int? = null,
    @ColumnInfo(name = "body_fat_pct") val bodyFatPct: Double? = null,
    @ColumnInfo(name = "life_stage") val lifeStage: String? = null,
    val allergens: String? = null,
    @ColumnInfo(name = "health_tags", defaultValue = "''") val healthTags: String = "",
    @ColumnInfo(name = "health_stages") val healthStages: String? = null,
    @ColumnInfo(name = "health_note") val healthNote: String? = null,
    @ColumnInfo(name = "nutrition_goal") val nutritionGoal: String? = null,
    @ColumnInfo(name = "nutrition_goals") val nutritionGoals: String? = null,
    @ColumnInfo(name = "calorie_target") val calorieTarget: Int? = null,
    @ColumnInfo(name = "updated_at", defaultValue = NOW_SECONDS) val updatedAt: Long = nowSeconds(),
)

@Entity(
    tableName = "cook_journal",
    indices = [Index(value = ["date"], name = "cook_journal_date_unique", unique = true)],
)
data class CookJournalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    @ColumnInfo(name = "photo_paths", defaultValue = "'[]'") val photoPaths: String = "[]",
    @ColumnInfo(name = "record_ids", defaultValue = "'[]'") val recordIds: String = "[]",
    val note: String? = null,
    @ColumnInfo(name = "created_at", defaultValue = NOW_SECONDS) val createdAt: Long = nowSeconds(),
    @ColumnInfo(name = "updated_at", defaultValue = NOW_SECONDS) val updatedAt: Long = nowSeconds(),
)
