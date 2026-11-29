package com.gij072858.foodbox.core.service.matcher

import com.gij072858.foodbox.core.data.AssetSource
import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.Recipe
import kotlinx.serialization.Serializable

// 对照 FoodBox-Go internal/services/matcher/matcher.go

/** 缺几样必需食材仍算「差一点」 */
const val ALMOST_THRESHOLD = 2

enum class MatchStatus(val wire: String) {
    CanCook("can"),
    Almost("almost"),
    FarAway("far");

    val label: String
        get() = when (this) {
            CanCook -> "现在能做"
            Almost -> "差一点"
            FarAway -> "差太多"
        }
}

data class MatchResult(
    val status: MatchStatus,
    val missing: List<Ingredient> = emptyList(),
    val optionalMissing: List<Ingredient> = emptyList(),
) {
    /** "缺：A、B" 或 "" */
    val missingLabel: String
        get() = if (missing.isEmpty()) "" else "缺：" + missing.joinToString("、") { it.name }
}

@Serializable
private data class AliasFile(val groups: List<AliasGroup> = emptyList())

@Serializable
private data class AliasGroup(val canonical: String = "", val aliases: List<String> = emptyList())

/** 别名表不可变，构造后线程安全 */
class MatcherService private constructor(private val canonical: Map<String, String>) {

    /** 规范名；不在别名表里的返回归一化后的原名 */
    fun canonical(name: String): String {
        val n = normalize(name)
        return canonical[n] ?: n
    }

    /**
     * 与桌面端的差异：只收未用完的条目。
     * 桌面端 v1 合同把用完的行也算在库，移动端按用户确认改为用完即缺。
     */
    fun stockSet(items: List<Item>): Set<String> {
        val stock = HashSet<String>(items.size * 2)
        for (it in items) {
            if (it.isDepleted) continue
            stock += canonical(it.name)
        }
        return stock
    }

    fun matchWithStock(rec: Recipe, stock: Set<String>): MatchResult {
        val missing = ArrayList<Ingredient>()
        val optional = ArrayList<Ingredient>()
        val counted = HashSet<String>()
        for (ing in rec.ingredients) {
            if (!ing.required) continue
            val key = canonical(ing.name)
            if (key in stock || key in counted) continue
            counted += key
            missing += ing
        }
        for (ing in rec.ingredients) {
            if (ing.required) continue
            val key = canonical(ing.name)
            if (key in stock || key in counted) continue
            counted += key
            optional += ing
        }
        val status = when {
            missing.isEmpty() -> MatchStatus.CanCook
            missing.size <= ALMOST_THRESHOLD -> MatchStatus.Almost
            else -> MatchStatus.FarAway
        }
        return MatchResult(status, missing, optional)
    }

    fun match(rec: Recipe, items: List<Item>): MatchResult = matchWithStock(rec, stockSet(items))

    /** 只建一次库存集合 */
    fun matchAll(recipes: List<Recipe>, items: List<Item>): Map<Long, MatchResult> {
        val stock = stockSet(items)
        val out = HashMap<Long, MatchResult>(recipes.size * 2)
        for (r in recipes) out[r.id] = matchWithStock(r, stock)
        return out
    }

    companion object {
        const val PATH = "data/alias_map.json"

        fun fromJson(raw: String): MatcherService {
            val file = FoodBoxJson.decodeFromString(AliasFile.serializer(), raw)
            // 按文件顺序写入，后写覆盖先写，与 Go map 赋值一致
            val map = HashMap<String, String>(file.groups.size * 3)
            for (g in file.groups) {
                val key = normalize(g.canonical)
                map[key] = key
                for (alias in g.aliases) map[normalize(alias)] = key
            }
            return MatcherService(map)
        }

        fun load(assets: AssetSource): MatcherService =
            fromJson(assets.open(PATH).use { it.readBytes().decodeToString() })

        /** 删除所有空白，逐码点转小写 */
        fun normalize(name: String): String {
            val sb = StringBuilder(name.length)
            var i = 0
            while (i < name.length) {
                val cp = name.codePointAt(i)
                i += Character.charCount(cp)
                if (isGoSpace(cp)) continue
                sb.appendCodePoint(Character.toLowerCase(cp))
            }
            return sb.toString()
        }

        /** Go unicode.IsSpace：Java isWhitespace 漏掉 U+0085 / U+00A0 / U+2007 / U+202F，又多认 U+001C–U+001F */
        internal fun isGoSpace(cp: Int): Boolean = when (cp) {
            in 0x09..0x0D, 0x20, 0x85, 0xA0, 0x1680 -> true
            in 0x2000..0x200A, 0x2028, 0x2029, 0x202F, 0x205F, 0x3000 -> true
            else -> false
        }
    }
}
