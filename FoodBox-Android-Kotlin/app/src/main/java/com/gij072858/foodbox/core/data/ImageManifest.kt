package com.gij072858.foodbox.core.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.jsonPrimitive

/**
 * images/manifest.json：食材名 / 主料与菜系名 -> 内置 WebP 相对路径。
 * images/recipes/index.json：内置菜名 -> 成品图相对路径。
 * 首次访问时在调用方线程读取，调用方负责放在 IO 上。
 */
class ImageManifest(private val assets: AssetSource) {

    private val tables: Tables by lazy { load() }

    private val recipes: Map<String, String> by lazy { loadRecipes() }

    /** 食材内置图的 Coil 地址，没有则 null */
    fun itemImage(name: String): String? = tables.items[name]?.let(AssetImages::uri)

    /** 取菜谱食材中第一张有图的 */
    fun firstImage(names: List<String>): String? = names.firstNotNullOfOrNull { itemImage(it) }

    /** 主料或菜系封面（猪肉、川菜、汤羹…），没有则 null */
    fun categoryImage(name: String): String? = tables.categories[name]?.let(AssetImages::uri)

    /** 内置菜的成品图，按菜名查；自建或改过名的菜为 null */
    fun recipeImage(name: String): String? = recipes[name]?.let(AssetImages::uri)

    /** 成品图的相对路径，供测试核对文件存在 */
    internal fun recipeImagePath(name: String): String? = recipes[name]

    val size: Int get() = tables.items.size

    val recipeCount: Int get() = recipes.size

    private class Tables(val items: Map<String, String>, val categories: Map<String, String>)

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private fun load(): Tables {
        val root = assets.open(PATH).use { FoodBoxJson.decodeFromStream(JsonObject.serializer(), it) }
        return Tables(items = table(root["items"]), categories = table(root["categories"]))
    }

    private fun table(node: JsonElement?): Map<String, String> {
        val entries = node as? JsonObject ?: return emptyMap()
        return buildMap {
            for ((name, value) in entries) {
                val image = (value as? JsonObject)?.get("image")?.jsonPrimitive?.contentOrNull
                if (!image.isNullOrEmpty()) put(name, image)
            }
        }
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private fun loadRecipes(): Map<String, String> {
        val root = assets.open(RECIPES_PATH).use { FoodBoxJson.decodeFromStream(JsonObject.serializer(), it) }
        return buildMap {
            for ((name, value) in root) {
                val image = (value as? JsonPrimitive)?.contentOrNull
                if (!image.isNullOrEmpty()) put(name, image)
            }
        }
    }

    companion object {
        const val PATH = "images/manifest.json"
        const val RECIPES_PATH = "images/recipes/index.json"
    }
}
