package com.gij072858.foodbox.core.domain

// 对照 FoodBox-Go internal/domain/recipe_version.go

/** 名称末尾的版本注：口水鸡（整鸡版）与 口水鸡(整鸡版) 都拆成 口水鸡 + 整鸡版 */
private val trailingVersionLabel = Regex("^(.+?)\\s*[（(]([^（）()]+)[)）]$")

/** 已存 versionGroup 优先；否则去掉名称末尾括号注；都没有则自成一组 */
fun versionGroupOf(r: Recipe): String {
    val group = r.versionGroup.trim()
    if (group.isNotEmpty()) return group
    val name = r.name.trim()
    trailingVersionLabel.find(name)?.let { return it.groupValues[1].trim() }
    return name
}

/** 名称末尾的版本注，没有则为 "" */
fun variantLabelOf(r: Recipe): String =
    trailingVersionLabel.find(r.name.trim())?.groupValues?.get(2)?.trim() ?: ""
