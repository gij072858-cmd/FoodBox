package com.gij072858.foodbox.core.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

// 对照 FoodBox-Go internal/domain/recipe.go；JSON 键名与 recipes.json 一致

@Serializable
enum class Difficulty(val wire: String) {
    @SerialName("easy") Easy("easy"),
    @SerialName("medium") Medium("medium"),
    @SerialName("hard") Hard("hard");

    companion object {
        fun of(wire: String?): Difficulty = entries.firstOrNull { it.wire == wire } ?: Easy
    }
}

@Serializable
data class Ingredient(
    val name: String = "",
    val amount: Double = 0.0,
    val unit: String = "",
    @SerialName("isRequired") val required: Boolean = false,
    @SerialName("isSeasoning") val seasoning: Boolean = false,
    val grams: Double? = null,
    val amountProvenance: String = "",
)

@Serializable
data class RecipeSource(
    val platform: String = "",
    val author: String = "",
    val url: String = "",
)

@Serializable
data class Recipe(
    @Transient val id: Long = 0,
    val name: String = "",
    val cuisine: String = "",
    val region: String = "",
    val mainCategory: String = "",
    val durationMinutes: Double? = null,
    val difficulty: Difficulty = Difficulty.Easy,
    val baseServings: Int = 0,
    val seasonMonths: List<Int> = emptyList(),
    val ingredients: List<Ingredient> = emptyList(),
    val intro: String = "",
    val source: RecipeSource? = null,
    val steps: List<Step> = emptyList(),
    val versionGroup: String = "",
    // 缺省或 null 视为 true，与 seed.go 的 probe 一致
    val isDish: Boolean = true,
) {
    /** "20 分钟" 或 "" */
    val durationText: String
        get() = durationMinutes?.let { trimFloat(it) + " 分钟" } ?: ""
}

@Serializable
data class Step(
    @Transient val id: Long = 0,
    @Transient val recipeId: Long = 0,
    val orderIndex: Int = 0,
    val instruction: String = "",
    val durationMinutes: Double? = null,
    val resources: List<String> = emptyList(),
    val safetyTag: String = "",
    val photoPaths: List<String> = emptyList(),
    val note: String = "",
    val videoPath: String = "",
    val completionCue: String = "",
)

/** 列表与年度回顾只读的标签列 */
data class RecipeBrief(
    val id: Long,
    val name: String,
    val cuisine: String,
    val region: String,
    val mainCategory: String,
)

/** 一位小数，去掉末尾 ".0"，对应 Go 的 TrimFloat */
fun trimFloat(v: Double): String {
    val s = String.format(java.util.Locale.ROOT, "%.1f", v)
    return if (s.endsWith(".0")) s.dropLast(2) else s
}
