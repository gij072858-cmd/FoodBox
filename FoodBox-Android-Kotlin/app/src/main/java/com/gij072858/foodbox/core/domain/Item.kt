package com.gij072858.foodbox.core.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

// 对照 FoodBox-Go internal/domain/item.go、catalog.go；时间统一为 Unix 秒

enum class ItemKind(val wire: String) {
    Ingredient("ingredient"),
    Seasoning("seasoning");

    companion object {
        fun of(wire: String?): ItemKind = entries.firstOrNull { it.wire == wire } ?: Ingredient
    }
}

enum class StorageLocation(val wire: String) {
    Fridge("fridge"),
    Freezer("freezer"),
    RoomTemp("roomTemp");

    companion object {
        fun of(wire: String?): StorageLocation = entries.firstOrNull { it.wire == wire } ?: Fridge
    }
}

enum class QuantityMode(val wire: String) {
    Precise("precise"),
    Granular("granular");

    companion object {
        fun of(wire: String?): QuantityMode = entries.firstOrNull { it.wire == wire } ?: Granular
    }
}

/** 空串表示未设置，与 Go 的零值一致 */
enum class GranularLevel(val wire: String) {
    Unset(""),
    Plenty("plenty"),
    Some("some"),
    Low("low");

    companion object {
        fun of(wire: String?): GranularLevel = entries.firstOrNull { it.wire == wire } ?: Unset
    }
}

data class Item(
    val id: Long = 0,
    val name: String,
    val category: String = "未分类",
    val kind: ItemKind = ItemKind.Ingredient,
    val quantityMode: QuantityMode = QuantityMode.Granular,
    val quantity: Double? = null,
    val unit: String = "",
    val granularLevel: GranularLevel = GranularLevel.Unset,
    val storedAt: Long? = null,
    val shelfLifeDays: Int? = null,
    val expireAt: Long? = null,
    val storageLocation: StorageLocation = StorageLocation.Fridge,
    val opened: Boolean? = null,
    val barcode: String = "",
    val imagePath: String = "",
    val introWhat: String = "",
    val introHow: String = "",
    val introStore: String = "",
    val introTip: String = "",
    val isCustom: Boolean = false,
    val isDepleted: Boolean = false,
    val note: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** 只读系统目录条目，来自 food_items.json */
@Serializable
data class FoodItem(
    val name: String = "",
    val category: String = "",
    val kind: String = "",
    val shelfLifeDays: Int? = null,
    val storageLocation: String = "",
    val introWhat: String = "",
    val introHow: String = "",
    val introStore: String = "",
    val introTip: String = "",
    @Transient val image: String = "",
)

data class CatalogGroup(
    val name: String,
    val items: List<FoodItem>,
)
