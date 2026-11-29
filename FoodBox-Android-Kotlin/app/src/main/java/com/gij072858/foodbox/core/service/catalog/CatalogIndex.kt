package com.gij072858.foodbox.core.service.catalog

import com.gij072858.foodbox.core.data.AssetSource
import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.domain.CatalogGroup
import com.gij072858.foodbox.core.domain.FoodItem
import com.gij072858.foodbox.core.domain.StarterPack
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.decodeFromStream

@Serializable
private data class StarterFile(val templates: List<StarterPack> = emptyList())

/**
 * 只读系统目录（food_items.json）与新手包模板（starter_packs.json）。
 * 不建表，与桌面端一致读进内存；构造后不可变。
 */
class CatalogIndex(
    /** 文件顺序 */
    val items: List<FoodItem>,
    val packs: List<StarterPack>,
) {
    /** 名称 -> 条目，对照桌面端 catalogIndex；重名取先出现的 */
    private val byName: Map<String, FoodItem> = LinkedHashMap<String, FoodItem>(items.size * 2).also { m ->
        for (it in items) m.putIfAbsent(it.name, it)
    }

    /** 分类按首次出现的顺序分组，供分类胶囊跳转 */
    val groups: List<CatalogGroup> = items.groupBy { it.category.ifEmpty { "未分类" } }
        .map { (name, list) -> CatalogGroup(name, list) }

    fun byName(name: String): FoodItem? = byName[name]

    val size: Int get() = items.size

    /** 对照 recomputeCatalogView：名称或分类子串，不区分大小写 */
    fun search(query: String): List<FoodItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return items
        return items.filter { it.name.lowercase().contains(q) || it.category.lowercase().contains(q) }
    }

    companion object {
        const val ITEMS_PATH = "data/food_items.json"
        const val PACKS_PATH = "data/starter_packs.json"

        @OptIn(ExperimentalSerializationApi::class)
        fun load(assets: AssetSource): CatalogIndex {
            val items = assets.open(ITEMS_PATH).use {
                FoodBoxJson.decodeFromStream(ListSerializer(FoodItem.serializer()), it)
            }
            val packs = assets.open(PACKS_PATH).use {
                FoodBoxJson.decodeFromStream(StarterFile.serializer(), it)
            }.templates
            return CatalogIndex(items, packs)
        }
    }
}
