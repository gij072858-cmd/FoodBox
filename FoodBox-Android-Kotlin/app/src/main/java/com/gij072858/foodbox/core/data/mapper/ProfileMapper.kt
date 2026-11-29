package com.gij072858.foodbox.core.data.mapper

import com.gij072858.foodbox.core.data.db.entity.ProfileEntity
import com.gij072858.foodbox.core.data.db.entity.ScheduleItemEntity
import com.gij072858.foodbox.core.domain.Profile
import com.gij072858.foodbox.core.domain.ScheduleItem
import com.gij072858.foodbox.core.domain.ScheduleStatus

internal fun ScheduleItemEntity.toDomain(): ScheduleItem = ScheduleItem(
    id = id,
    recipeId = recipeId,
    addedAt = addedAt,
    servings = servings.coerceAtLeast(1),
    status = ScheduleStatus.of(status),
    meal = meal,
    plannedFor = plannedFor,
)

/** 实体 xp 为 Long，模型为 Int */
internal fun ProfileEntity.toDomain(): Profile = Profile(
    id = id,
    nickname = nickname,
    avatarPath = avatarPath.orEmpty(),
    backgroundPath = backgroundPath.orEmpty(),
    xp = xp.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt(),
    totalMeals = totalMeals,
    favoriteRecipes = decodeIds(favoriteRecipeIds),
    cookedRecipes = decodeIds(cookedRecipeIds),
    wantedRecipes = decodeIds(wantedRecipeIds),
    reminderMode = reminderMode,
)
