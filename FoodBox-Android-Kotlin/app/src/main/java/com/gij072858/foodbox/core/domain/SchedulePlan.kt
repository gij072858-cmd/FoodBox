package com.gij072858.foodbox.core.domain

import kotlinx.serialization.Serializable

// 对照 FoodBox-Go internal/domain/schedule_plan.go；排程算法留到 core/service（M2）

/** steps.resources 中的资源键 */
object Resources {
    const val HAND = "hand"
    const val STOVE = "stove"
    const val BOARD = "board"
    const val WAITING = "waiting"
}

/** 一队菜的并行计划：每个资源槽一条泳道，加上页面展示的汇总 */
@Serializable
data class Timeline(
    val lanes: List<TimelineLane> = emptyList(),
    /** 按开始分钟、队列位置、步骤序排列的执行顺序 */
    val steps: List<TimelineStep> = emptyList(),
    val totalMinutes: Int = 0,
    val serialMinutes: Int = 0,
    val savedMinutes: Int = 0,
    val stoveCount: Int = 0,
) {
    val isEmpty: Boolean get() = lanes.isEmpty() || totalMinutes == 0
}

@Serializable
data class TimelineLane(
    val resource: String,
    /** 资源内 1 起的序号 */
    val slot: Int,
    /** 如 "灶台 2" */
    val label: String,
    val start: Int,
    val end: Int,
    val steps: List<TimelineStep>,
)

@Serializable
data class TimelineStep(
    val recipeId: Long,
    val recipeName: String,
    val order: Int,
    val stepIndex: Int,
    val servings: Int,
    val instruction: String,
    val start: Int,
    val end: Int,
    val resource: String,
    val resources: List<String>,
    /** 可走开的被动等待步骤，掌序可挂计时 */
    val waiting: Boolean,
) {
    val minutes: Int get() = end - start
}

data class RunLine(
    val recipeId: Long,
    val recipeName: String,
    val stepIndex: Int,
    val text: String,
    val minutes: Int,
    val waiting: Boolean,
)

data class PrepLine(
    val name: String,
    /** 0 表示适量 */
    val needed: Double,
    val unit: String,
    val recipes: List<String>,
    val inStock: Boolean,
    val have: Double,
    val missing: Double,
    /** fresh / staple / seasoning */
    val group: String,
    val seasoning: Boolean,
    val rawMeat: Boolean,
)

val PrepGroups: List<String> = listOf("fresh", "staple", "seasoning")

fun prepGroupTitle(group: String): String = when (group) {
    "fresh" -> "生鲜"
    "staple" -> "底料"
    "seasoning" -> "调料"
    else -> ""
}

data class PrepGroup(
    val group: String,
    val title: String,
    val lines: List<PrepLine>,
)

/** 结算对仓库的一次写入 */
data class StockChange(
    val itemId: Long,
    val name: String,
    val unit: String,
    val precise: Boolean,
    val before: Double = 0.0,
    val after: Double = 0.0,
    val beforeLevel: GranularLevel = GranularLevel.Unset,
    val afterLevel: GranularLevel = GranularLevel.Unset,
    val depleted: Boolean = false,
    val recipes: List<String> = emptyList(),
    val skipped: Boolean = false,
    val reason: String = "",
) {
    val text: String
        get() {
            if (skipped) return "$name $reason"
            if (precise) {
                val b = amountText(before, unit)
                val a = if (depleted) "用完" else amountText(after, unit)
                return "$name $b → $a"
            }
            if (depleted) return "$name ${granularText(beforeLevel)} → 用完"
            return "$name ${granularText(beforeLevel)} → ${granularText(afterLevel)}"
        }
}

data class SettlePreview(
    val recipeIds: List<Long>,
    val dishes: Int,
    val xp: Int,
    val changes: List<StockChange>,
) {
    val deducted: Int get() = changes.count { !it.skipped }
    val skippedCount: Int get() = changes.size - deducted
}

fun granularText(level: GranularLevel): String = when (level) {
    GranularLevel.Plenty -> "充足"
    GranularLevel.Some -> "还有一些"
    GranularLevel.Low -> "快没了"
    GranularLevel.Unset -> "已用完"
}

fun amountText(v: Double, unit: String): String =
    if (unit.isEmpty()) trimFloat(v) else trimFloat(v) + " " + unit
