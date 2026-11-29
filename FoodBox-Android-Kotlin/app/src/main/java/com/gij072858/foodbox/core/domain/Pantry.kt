package com.gij072858.foodbox.core.domain

import kotlinx.serialization.Serializable

// 对照 FoodBox-Go internal/domain/pantry.go

@Serializable
data class StarterPack(
    val id: String = "",
    val region: String = "",
    val core: List<String> = emptyList(),
    val optional: List<String> = emptyList(),
)

data class ShoppingLine(
    val name: String,
    val needed: Double,
    val unit: String,
    val recipe: String,
    val inPantry: Boolean,
    val depleted: Boolean,
    val fromPantry: Boolean,
)

enum class PantryZone(val wire: String) {
    Fresh("fresh"),
    Staple("staple"),
}

val StapleCategories: Set<String> = setOf("干货", "腌渍", "罐头", "酒饮", "干香辛料", "复合调味")

val StapleNames: Set<String> = setOf("洋葱", "生姜", "蒜", "干葱头", "嫩姜", "红葱头")

fun zoneOf(it: Item): PantryZone =
    if (it.kind == ItemKind.Seasoning || it.category in StapleCategories || it.name in StapleNames) {
        PantryZone.Staple
    } else {
        PantryZone.Fresh
    }

/** 3 天内过期，或粗粒度为 low */
fun Item.needsEatingFirst(nowSec: Long): Boolean {
    if (isDepleted) return false
    if (granularLevel == GranularLevel.Low) return true
    val exp = expireAt ?: return false
    return exp - nowSec <= 3L * 24 * 3600
}

fun Item.remainingText(): String {
    if (isDepleted) return "已用完"
    if (quantityMode == QuantityMode.Precise && quantity != null) return trimFloat(quantity) + " " + unit
    return when (granularLevel) {
        GranularLevel.Plenty -> "充足"
        GranularLevel.Low -> "快没了"
        else -> "还有一些"
    }
}
