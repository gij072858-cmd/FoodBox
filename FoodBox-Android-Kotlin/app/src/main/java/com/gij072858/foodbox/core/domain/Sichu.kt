package com.gij072858.foodbox.core.domain

// 对照 FoodBox-Go internal/domain/sichu.go

/** 本人身体档案，私厨热量目标的唯一来源；isSelf 成员行在同一事务内镜像 */
data class SichuProfile(
    val heightCm: Int = 0,
    val weightKg: Int = 0,
    val age: Int = 0,
    val sex: String = "",
    val activityLevel: String = "",
    val targetWeightKg: Int = 0,
    val bodyFatPct: Double = 0.0,
    val lifeStage: String = "",
    val allergens: String = "",
    val healthStages: String = "",
    val healthTags: String = "",
    val healthNote: String = "",
    val nutritionGoal: String = "",
    val nutritionGoals: String = "",
    val calorieTarget: Int = 0,
    val restrictions: String = "",
    val allergyNote: String = "",
    val exploreRatio: Double = 0.3,
    val targetMeals: String = "",
)

data class MemberProfile(
    val id: Long = 0,
    val name: String,
    val role: String,
    val isSelf: Boolean = false,
    val heightCm: Int = 0,
    val weightKg: Int = 0,
    val age: Int = 0,
    val sex: String = "",
    val activityLevel: String = "",
    val targetWeightKg: Int = 0,
    val bodyFatPct: Double = 0.0,
    val lifeStage: String = "",
    val allergens: String = "",
    val healthTags: String = "",
    val healthStages: String = "",
    val healthNote: String = "",
    val nutritionGoal: String = "",
    val nutritionGoals: String = "",
    val calorieTarget: Int = 0,
)

object NutritionGoals {
    const val BALANCED = "均衡"
    const val CUT_FAT = "减脂"
    const val BULK = "增肌"
    const val SUGAR = "控糖"
    const val LOW_PURINE = "低嘌呤"

    val all: List<String> = listOf(BALANCED, CUT_FAT, BULK, SUGAR, LOW_PURINE)
}

object ActivityLevels {
    const val SEDENTARY = "sedentary"
    const val LIGHT = "light"
    const val MODERATE = "moderate"
    const val ACTIVE = "active"
    const val VERY_ACTIVE = "veryActive"

    fun label(level: String): String = when (level) {
        LIGHT -> "轻度活动"
        MODERATE -> "中度活动"
        ACTIVE -> "高强度活动"
        VERY_ACTIVE -> "极高强度"
        else -> "久坐少动"
    }
}
