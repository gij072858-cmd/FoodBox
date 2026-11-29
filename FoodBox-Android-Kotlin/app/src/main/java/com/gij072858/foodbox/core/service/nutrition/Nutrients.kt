package com.gij072858.foodbox.core.service.nutrition

// 对照 FoodBox-Go internal/services/nutrition/api.go；数字均为估算

object Coverage {
    const val FULL = "full"
    const val PARTIAL = "partial"
    const val NONE = "none"

    private fun rank(c: String): Int = when (c) {
        FULL -> 2
        PARTIAL -> 1
        else -> 0
    }

    /** 取较弱的一档 */
    fun weaker(a: String, b: String): String = if (rank(b) < rank(a)) b else a
}

/** 一道菜每份基础份量的估算 */
data class Nutrients(
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val fatG: Double = 0.0,
    val carbG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val purineMg: Double = 0.0,
    /** full / partial / none：食材表实际覆盖了多少 */
    val coverage: String = "",
) {
    operator fun plus(o: Nutrients): Nutrients = Nutrients(
        kcal = kcal + o.kcal,
        proteinG = proteinG + o.proteinG,
        fatG = fatG + o.fatG,
        carbG = carbG + o.carbG,
        fiberG = fiberG + o.fiberG,
        sodiumMg = sodiumMg + o.sodiumMg,
        purineMg = purineMg + o.purineMg,
        coverage = Coverage.weaker(coverage, o.coverage),
    )

    fun scale(k: Double): Nutrients = copy(
        kcal = kcal * k,
        proteinG = proteinG * k,
        fatG = fatG * k,
        carbG = carbG * k,
        fiberG = fiberG * k,
        sodiumMg = sodiumMg * k,
        purineMg = purineMg * k,
    )

    val hasData: Boolean get() = kcal > 0 || proteinG > 0
}

/** 一行食材对菜式估算的贡献；营养数值按每份，grams 为整行重量 */
data class Contribution(
    val name: String,
    val grams: Double = 0.0,
    val servedGrams: Double = 0.0,
    val matched: Boolean = false,
    /** 重量来自典型份量而非用量 */
    val inferred: Boolean = false,
    /** 单位无法换算（罐 / 包 / 份…），重量是猜的 */
    val unknownUnit: Boolean = false,
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val fatG: Double = 0.0,
    val carbG: Double = 0.0,
    val fiberG: Double = 0.0,
    val sodiumMg: Double = 0.0,
    val purineMg: Double = 0.0,
    val purineKnown: Boolean = false,
)

/** 列表与详情共用：每份估算 + 最高嘌呤档 */
data class DishNutrition(
    val nutrients: Nutrients,
    val purine: PurineLevel,
)
