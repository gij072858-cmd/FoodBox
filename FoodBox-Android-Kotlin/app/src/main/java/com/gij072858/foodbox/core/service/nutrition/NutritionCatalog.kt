package com.gij072858.foodbox.core.service.nutrition

import com.gij072858.foodbox.core.data.AssetSource
import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.service.matcher.MatcherService
import kotlinx.serialization.Serializable

// 对照 FoodBox-Go internal/services/nutrition/catalog.go 与 purine.go 的 Catalog 方法
// 诚实规则：查不到的名字照实报告；没有用量按典型份量并标为部分；嘌呤只累加表里有数的

/** food_nutrition.json 的一行，每 100 g 可食部 */
@Serializable
data class NutritionEntry(
    val name: String = "",
    val category: String = "",
    val energyKcal: Double? = null,
    val proteinG: Double? = null,
    val fatG: Double? = null,
    val carbG: Double? = null,
    val fiberG: Double? = null,
    val sodiumMg: Double? = null,
    val purineMg: Double? = null,
    val purineLevel: String = "",
    val gi: Double? = null,
    val giLevel: String = "",
    val edibleFactor: Double? = null,
    val coverage: String = "",
)

@Serializable
private data class PurineFile(
    val thresholds: Thresholds = Thresholds(),
    val items: Map<String, Double> = emptyMap(),
)

@Serializable
private data class Thresholds(val lowBelow: Double = 0.0, val mediumBelow: Double = 0.0)

@Serializable
private data class AliasFile(val groups: List<AliasGroup> = emptyList())

@Serializable
private data class AliasGroup(val canonical: String = "", val aliases: List<String> = emptyList())

/** 构造后不可变，可跨线程共享 */
class NutritionCatalog private constructor(
    private val entries: Map<String, NutritionEntry>,
    private val aliases: Map<String, String>,
    private val purines: Map<String, Double>,
    private val purineLow: Double,
    private val purineMedium: Double,
) {

    val size: Int get() = entries.size

    /** 先按原名查，再按别名组的规范名查 */
    fun lookup(name: String): NutritionEntry? {
        val key = normalize(name)
        entries[key]?.let { return it }
        val canonical = aliases[key]
        if (canonical != null && canonical != key) return entries[canonical]
        return null
    }

    /** 别名组规范名；对照 aggregator.go Canonical，聚合器本身留到营养页 */
    fun canonical(name: String): String {
        val key = normalize(name)
        return aliases[key] ?: key
    }

    /** 一道菜每份基础份量的估算 */
    fun recipe(rec: Recipe): Nutrients = sumContributions(breakdown(rec))

    /** 每行食材称重查表，一行一条 */
    fun breakdown(rec: Recipe): List<Contribution> {
        if (rec.ingredients.isEmpty()) return emptyList()
        val servings = if (rec.baseServings <= 0) 1 else rec.baseServings
        val out = ArrayList<Contribution>(rec.ingredients.size)
        for (ing in rec.ingredients) {
            val g = Units.ingredientGrams(ing)
            val entry = lookup(ing.name)
            var part = Contribution(
                name = ing.name,
                grams = g.grams,
                inferred = g.inferred,
                unknownUnit = g.unknownUnit,
                matched = entry != null,
            )
            if (entry != null && part.grams > 0) {
                val served = part.grams / servings
                var factor = served / 100
                val edible = entry.edibleFactor
                if (edible != null && edible > 0 && edible <= 1) factor *= edible
                part = part.copy(
                    servedGrams = served,
                    kcal = (entry.energyKcal ?: 0.0) * factor,
                    proteinG = (entry.proteinG ?: 0.0) * factor,
                    fatG = (entry.fatG ?: 0.0) * factor,
                    carbG = (entry.carbG ?: 0.0) * factor,
                    fiberG = (entry.fiberG ?: 0.0) * factor,
                    sodiumMg = (entry.sodiumMg ?: 0.0) * factor,
                    purineKnown = entry.purineMg != null,
                    purineMg = (entry.purineMg ?: 0.0) * factor,
                )
            }
            out += part
        }
        return out
    }

    /** 表里的数优先，其次该行自带档位，最后关键词 */
    fun levelFor(name: String): PurineLevel {
        lookup(name)?.let { e ->
            e.purineMg?.let { return Purine.levelFromMg(it, purineLow, purineMedium) }
            val l = PurineLevel.ofLabel(e.purineLevel)
            if (l.severity > 0) return l
        }
        purines[normalize(name)]?.let { return Purine.levelFromMg(it, purineLow, purineMedium) }
        return Purine.keywordLevel(name)
    }

    /** 所有食材里最高的一档 */
    fun dishLevel(names: List<String>): PurineLevel {
        var worst = PurineLevel.Unknown
        for (name in names) {
            val l = levelFor(name)
            if (l.severity > worst.severity) worst = l
        }
        return worst
    }

    fun dish(rec: Recipe): DishNutrition = DishNutrition(recipe(rec), dishLevel(rec.ingredients.map { it.name }))

    companion object {
        const val NUTRITION_PATH = "data/food_nutrition.json"
        const val PURINE_PATH = "data/food_purine.json"
        const val ALIAS_PATH = MatcherService.PATH

        fun load(assets: AssetSource): NutritionCatalog = fromJson(
            nutrition = assets.open(NUTRITION_PATH).use { it.readBytes().decodeToString() },
            purine = assets.open(PURINE_PATH).use { it.readBytes().decodeToString() },
            alias = assets.open(ALIAS_PATH).use { it.readBytes().decodeToString() },
        )

        /** 先读嘌呤附表与别名，再读主表，主表缺嘌呤时从附表补 */
        fun fromJson(nutrition: String, purine: String, alias: String): NutritionCatalog {
            val pf = FoodBoxJson.decodeFromString(PurineFile.serializer(), purine)
            val purines = HashMap<String, Double>(pf.items.size * 2)
            for ((name, mg) in pf.items) {
                val key = normalize(name)
                if (key.isNotEmpty()) purines[key] = mg
            }
            val low = if (pf.thresholds.lowBelow > 0) pf.thresholds.lowBelow else Purine.DEFAULT_LOW_BELOW
            val medium = if (pf.thresholds.mediumBelow > low) pf.thresholds.mediumBelow else Purine.DEFAULT_MEDIUM_BELOW

            val af = FoodBoxJson.decodeFromString(AliasFile.serializer(), alias)
            val aliases = HashMap<String, String>(af.groups.size * 3)
            for (g in af.groups) {
                val key = normalize(g.canonical)
                if (key.isEmpty()) continue
                aliases[key] = key
                for (a in g.aliases) {
                    val n = normalize(a)
                    if (n.isNotEmpty()) aliases[n] = key
                }
            }

            val rows = FoodBoxJson.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(NutritionEntry.serializer()),
                nutrition,
            )
            val entries = HashMap<String, NutritionEntry>(rows.size * 2)
            for (row in rows) {
                val key = normalize(row.name)
                if (key.isEmpty()) continue
                var e = row
                if (e.purineMg == null) purines[key]?.let { e = e.copy(purineMg = it) }
                val mg = e.purineMg
                if (mg != null && e.purineLevel.isEmpty()) e = e.copy(purineLevel = Purine.levelFromMg(mg).label)
                entries[key] = e
            }
            return NutritionCatalog(entries, aliases, purines, low, medium)
        }

        /** 与 Matcher 不同：只把 ASCII 大写转小写，汉字之外的大小写保持原样 */
        fun normalize(name: String): String {
            val trimmed = trimGoSpace(name)
            val sb = StringBuilder(trimmed.length)
            var i = 0
            while (i < trimmed.length) {
                val cp = trimmed.codePointAt(i)
                i += Character.charCount(cp)
                if (MatcherService.isGoSpace(cp)) continue
                sb.appendCodePoint(if (cp in 'A'.code..'Z'.code) cp + ('a' - 'A') else cp)
            }
            return sb.toString()
        }

        private fun trimGoSpace(s: String): String {
            var start = 0
            var end = s.length
            while (start < end) {
                val cp = s.codePointAt(start)
                if (!MatcherService.isGoSpace(cp)) break
                start += Character.charCount(cp)
            }
            while (end > start) {
                val cp = s.codePointBefore(end)
                if (!MatcherService.isGoSpace(cp)) break
                end -= Character.charCount(cp)
            }
            return s.substring(start, end)
        }

        /** 加总一道菜各行并评覆盖度：全部按用量称重且查到为 full，有猜测或未知为 partial，一样没对上为 none */
        fun sumContributions(parts: List<Contribution>): Nutrients {
            var kcal = 0.0
            var protein = 0.0
            var fat = 0.0
            var carb = 0.0
            var fiber = 0.0
            var sodium = 0.0
            var purine = 0.0
            var weighed = 0
            var matched = 0
            var clean = true
            for (p in parts) {
                if (p.grams <= 0) {
                    clean = false
                    continue
                }
                weighed++
                if (p.inferred || p.unknownUnit) clean = false
                if (!p.matched) {
                    clean = false
                    continue
                }
                matched++
                kcal += p.kcal
                protein += p.proteinG
                fat += p.fatG
                carb += p.carbG
                fiber += p.fiberG
                sodium += p.sodiumMg
                purine += p.purineMg
            }
            val coverage = when {
                weighed == 0 || matched == 0 -> Coverage.NONE
                clean && matched == weighed -> Coverage.FULL
                else -> Coverage.PARTIAL
            }
            return Nutrients(kcal, protein, fat, carb, fiber, sodium, purine, coverage)
        }
    }
}
