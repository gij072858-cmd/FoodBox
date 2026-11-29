package com.gij072858.foodbox.feature.m3

import com.gij072858.foodbox.core.domain.MemberProfile
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals

/** 一桌用餐人数（成员 + 临时客）上限。 */
internal const val MaxDiners = 10
internal const val SelfDinerId = 0L

internal fun List<MemberProfile>.withSelf(): List<MemberProfile> =
    listOf(firstOrNull { it.isSelf } ?: MemberProfile(name = "本人", role = "adult", isSelf = true)) +
        filterNot { it.isSelf }

internal fun mealSummary(meals: Set<String>): String {
    val ordered = ScheduleMeals.planned.filter { it in meals }
    return when (ordered.size) {
        3 -> "三餐"
        2 -> ordered.joinToString("") { it.take(1) }
        else -> ordered.firstOrNull().orEmpty()
    }
}

internal fun toggleMealSelection(meals: Set<String>, meal: String): Set<String> = when {
    meal !in ScheduleMeals.planned -> meals
    meal !in meals -> meals + meal
    meals.size > 1 -> meals - meal
    else -> meals
}

internal data class TableSelection(val memberIds: Set<Long> = setOf(SelfDinerId), val guests: Int = 0) {
    val total: Int get() = memberIds.size + guests

    fun toggleMember(id: Long): TableSelection {
        val selected = if (id in memberIds) memberIds - id else memberIds + id
        return if (selected.size + guests in 1..MaxDiners) copy(memberIds = selected) else this
    }

    fun stepGuest(delta: Int): TableSelection {
        val count = guests + delta
        return if (count >= 0 && memberIds.size + count in 1..MaxDiners) copy(guests = count) else this
    }

    fun retainMembers(ids: Set<Long>): TableSelection {
        val selected = memberIds.intersect(ids + SelfDinerId)
        return copy(memberIds = if (selected.isEmpty() && guests == 0) setOf(SelfDinerId) else selected)
    }
}
