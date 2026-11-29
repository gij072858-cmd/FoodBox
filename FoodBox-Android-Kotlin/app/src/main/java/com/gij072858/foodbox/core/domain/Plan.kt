package com.gij072858.foodbox.core.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// 对照 FoodBox-Go internal/domain/plan.go、schedule_run.go；时间统一为 Unix 秒

enum class ScheduleStatus(val wire: String) {
    Pending("pending"),
    Planned("planned"),
    Done("done");

    companion object {
        fun of(wire: String?): ScheduleStatus = entries.firstOrNull { it.wire == wire } ?: Pending
    }
}

/** meal 为 早餐/午餐/晚餐；空串是从菜谱页直接加入的「本桌」组 */
data class ScheduleItem(
    val id: Long = 0,
    val recipeId: Long,
    val addedAt: Long = 0,
    val servings: Int = 2,
    val status: ScheduleStatus = ScheduleStatus.Pending,
    val meal: String = "",
    val plannedFor: Long? = null,
)

/** 同一餐结算的菜共享 completedAt 与 sessionSeconds */
data class Record(
    val id: Long = 0,
    val recipeId: Long,
    val completedAt: Long,
    val note: String = "",
    val xpGained: Int = 0,
    val sessionSeconds: Int? = null,
)

data class CookJournal(
    val id: Long = 0,
    val date: String,
    val photoPaths: List<String> = emptyList(),
    val recordIds: List<Long> = emptyList(),
    val note: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** 问卷画像，单行 */
data class UserProfile(
    val stoveCount: Int = 2,
    val cookware: String = "{}",
    val hometown: String = "",
    val ageRange: String = "",
    val spicy: String = "",
    val saltiness: String = "",
    val restrictions: String = "",
    val allergyNote: String = "",
    val householdSize: Int = 1,
    val householdMix: String = "{\"adult\":1,\"kid\":0,\"elder\":0}",
    val onboarded: Boolean = false,
    val version: Int = 1,
)

const val DefaultProfileNickname = "食匣用户"
const val MaxProfileNicknameLength = 12

/** 账号行：昵称、XP、三份菜单列表 */
data class Profile(
    val id: Long = 1,
    val nickname: String = DefaultProfileNickname,
    val avatarPath: String = "",
    val backgroundPath: String = "",
    val xp: Int = 0,
    val totalMeals: Int = 0,
    val favoriteRecipes: List<Long> = emptyList(),
    val cookedRecipes: List<Long> = emptyList(),
    val wantedRecipes: List<Long> = emptyList(),
    val reminderMode: String = "vibrate",
)

/** 掌序进度，存为 app_meta JSON，关掉应用后回到同一步 */
@Serializable
data class RunSession(
    val recipeIds: List<Long> = emptyList(),
    val meal: String = "",
    val step: Int = 0,
    val startedAt: Long = 0,
    val paused: Boolean = false,
    val pausedFor: Int = 0,
    val updatedAt: Long = 0,
    val hang: List<HangSnapshot> = emptyList(),
    /** M2 millisecond clock; legacy Unix-second fields above remain decodable. */
    val startedAtMs: Long = 0,
    val pausedForMs: Long = 0,
    val pauseStartedAtMs: Long = 0,
    val updatedAtMs: Long = 0,
    val lines: List<RunStepSnapshot> = emptyList(),
    val servings: Map<Long, Int> = emptyMap(),
    val totalMinutes: Int = 0,
    val timeline: Timeline? = null,
) {
    fun elapsedSeconds(now: Long): Int {
        if (startedAtMs > 0) {
            val end = if (paused && pauseStartedAtMs > 0) pauseStartedAtMs else now
            return ((end - startedAtMs - pausedForMs).coerceAtLeast(0) / 1000).toInt()
        }
        if (startedAt == 0L) return 0
        val nowSeconds = if (now > 10_000_000_000L) now / 1000 else now
        return ((nowSeconds - startedAt).toInt() - pausedFor).coerceAtLeast(0)
    }

    val isEmpty: Boolean get() = recipeIds.isEmpty()
}

/** Immutable run order, preserved even when a recipe is edited mid-cook. */
@Serializable
data class RunStepSnapshot(
    val recipeId: Long,
    val recipeName: String,
    val stepIndex: Int,
    val stepsInDish: Int,
    val text: String,
    val completionCue: String = "",
    val minutes: Int,
    val waiting: Boolean,
)

/** 运行中的计时存结束时刻；冻结的存剩余秒数 */
@Serializable
data class HangSnapshot(
    val line: Int = 0,
    val title: String = "",
    val endAt: Long = 0,
    @SerialName("totalSeconds") val total: Int = 0,
    val paused: Boolean = false,
    @SerialName("pausedRemainingSeconds") val remaining: Int = 0,
    val endAtMs: Long = 0,
    val totalMs: Long = 0,
    val remainingMs: Long = 0,
    val notified: Boolean = false,
    val pausedByRun: Boolean = false,
)
