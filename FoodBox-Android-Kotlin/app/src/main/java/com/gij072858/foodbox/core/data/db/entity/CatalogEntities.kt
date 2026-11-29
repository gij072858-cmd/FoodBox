package com.gij072858.foodbox.core.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// 列名、默认值、索引逐列对照 FoodBox-Go internal/data/sqlite/migrations.go v1+v2+v3

internal const val NOW_SECONDS = "(strftime('%s','now'))"

internal fun nowSeconds(): Long = System.currentTimeMillis() / 1000

@Entity(tableName = "app_meta")
data class AppMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Entity(
    tableName = "items",
    indices = [
        Index(value = ["name"], name = "idx_items_name"),
        Index(value = ["category"], name = "idx_items_category"),
    ],
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(defaultValue = "'未分类'") val category: String = "未分类",
    @ColumnInfo(defaultValue = "'ingredient'") val kind: String = "ingredient",
    @ColumnInfo(name = "quantity_mode", defaultValue = "'granular'") val quantityMode: String = "granular",
    val quantity: Double? = null,
    val unit: String? = null,
    @ColumnInfo(name = "granular_level") val granularLevel: String? = null,
    @ColumnInfo(name = "stored_at") val storedAt: Long? = null,
    @ColumnInfo(name = "shelf_life_days") val shelfLifeDays: Int? = null,
    @ColumnInfo(name = "expire_at") val expireAt: Long? = null,
    @ColumnInfo(name = "storage_location", defaultValue = "'fridge'") val storageLocation: String = "fridge",
    val opened: Boolean? = null,
    val barcode: String? = null,
    @ColumnInfo(name = "image_path") val imagePath: String? = null,
    @ColumnInfo(name = "intro_what") val introWhat: String? = null,
    @ColumnInfo(name = "intro_how") val introHow: String? = null,
    @ColumnInfo(name = "intro_store") val introStore: String? = null,
    @ColumnInfo(name = "intro_tip") val introTip: String? = null,
    @ColumnInfo(name = "is_custom", defaultValue = "0") val isCustom: Boolean = false,
    @ColumnInfo(name = "is_depleted", defaultValue = "0") val isDepleted: Boolean = false,
    val note: String? = null,
    @ColumnInfo(name = "created_at", defaultValue = NOW_SECONDS) val createdAt: Long = nowSeconds(),
    @ColumnInfo(name = "updated_at", defaultValue = NOW_SECONDS) val updatedAt: Long = nowSeconds(),
)

@Entity(
    tableName = "recipes",
    indices = [
        Index(value = ["name"], name = "idx_recipes_name"),
        Index(value = ["region"], name = "idx_recipes_region"),
        Index(value = ["main_category"], name = "idx_recipes_main_category"),
        Index(value = ["cuisine"], name = "idx_recipes_cuisine"),
    ],
)
data class RecipeEntity(
    // 种子菜谱 id 由导入顺序决定，不自增
    @PrimaryKey val id: Long,
    val name: String,
    val cuisine: String? = null,
    val region: String? = null,
    @ColumnInfo(name = "main_category") val mainCategory: String? = null,
    // 桌面端声明 INTEGER，但种子含 0.5 等小数，SQLite 实存 REAL；这里按 REAL 保真
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Double? = null,
    @ColumnInfo(defaultValue = "'easy'") val difficulty: String = "easy",
    @ColumnInfo(name = "base_servings", defaultValue = "2") val baseServings: Int = 2,
    @ColumnInfo(name = "season_months", defaultValue = "'[]'") val seasonMonths: String = "[]",
    @ColumnInfo(defaultValue = "'[]'") val ingredients: String = "[]",
    val intro: String? = null,
    @ColumnInfo(name = "version_group") val versionGroup: String? = null,
    @ColumnInfo(name = "source_platform") val sourcePlatform: String? = null,
    @ColumnInfo(name = "source_author") val sourceAuthor: String? = null,
    @ColumnInfo(name = "source_url") val sourceUrl: String? = null,
    @ColumnInfo(name = "is_dish", defaultValue = "1") val isDish: Boolean = true,
    @ColumnInfo(name = "created_at", defaultValue = NOW_SECONDS) val createdAt: Long = nowSeconds(),
    @ColumnInfo(name = "updated_at", defaultValue = NOW_SECONDS) val updatedAt: Long = nowSeconds(),
    // v2 追加列
    @ColumnInfo(name = "cover_image_path") val coverImagePath: String? = null,
    @ColumnInfo(defaultValue = "'official'") val source: String = "official",
    @ColumnInfo(name = "sharer_name") val sharerName: String? = null,
    @ColumnInfo(name = "mood_tag") val moodTag: String? = null,
    @ColumnInfo(name = "review_status", defaultValue = "'accepted'") val reviewStatus: String = "accepted",
    @ColumnInfo(name = "shared_at") val sharedAt: Long? = null,
)

@Entity(
    tableName = "steps",
    foreignKeys = [
        ForeignKey(
            entity = RecipeEntity::class,
            parentColumns = ["id"],
            childColumns = ["recipe_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["recipe_id", "order_index"], name = "idx_steps_recipe")],
)
data class StepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "recipe_id") val recipeId: Long,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    val instruction: String,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Double? = null,
    @ColumnInfo(defaultValue = "'[]'") val resources: String = "[]",
    @ColumnInfo(name = "safety_tag", defaultValue = "'none'") val safetyTag: String = "none",
    @ColumnInfo(name = "photo_paths", defaultValue = "'[]'") val photoPaths: String = "[]",
    val note: String? = null,
    @ColumnInfo(name = "video_path") val videoPath: String? = null,
    @ColumnInfo(name = "completion_cue") val completionCue: String? = null,
)
