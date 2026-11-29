package com.gij072858.foodbox.core.service.pantry

import com.gij072858.foodbox.core.domain.FoodItem
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.ItemKind
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.PantryZone
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.ScheduleItem
import com.gij072858.foodbox.core.domain.ShoppingLine
import com.gij072858.foodbox.core.domain.StorageLocation
import com.gij072858.foodbox.core.domain.zoneOf
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import com.gij072858.foodbox.core.service.schedule.SchedulePlanner
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// 对照 FoodBox-Go internal/app/pantry_data.go 与 pantry_views.go 的纯规则部分

const val DAY_SECONDS = 86_400L

/** 仓库常驻分段与按需显示的到期分段。 */
enum class PantryFilter(val label: String) {
    All("全部"),
    InUse("在用"),
    Depleted("用完"),
    Expiring("临期"),
    Expired("已过期"),
}

object PantryRules {
    val DefaultGranularLevel = GranularLevel.Plenty

    fun expiryFilter(item: Item, nowSec: Long): PantryFilter? {
        val expiry = item.expireAt ?: return null
        if (item.isDepleted) return null
        return when {
            expiry <= nowSec -> PantryFilter.Expired
            expiry - nowSec <= 3 * DAY_SECONDS -> PantryFilter.Expiring
            else -> null
        }
    }

    /** 对照 recomputePantryView：先分段，再按名称或分类子串搜索 */
    fun filter(items: List<Item>, filter: PantryFilter, query: String, nowSec: Long): List<Item> {
        val q = query.trim().lowercase()
        return items.filter { it ->
            val pass = when (filter) {
                PantryFilter.All -> true
                PantryFilter.InUse -> !it.isDepleted
                PantryFilter.Depleted -> it.isDepleted
                PantryFilter.Expiring, PantryFilter.Expired -> expiryFilter(it, nowSec) == filter
            }
            pass && (q.isEmpty() || it.name.lowercase().contains(q) || it.category.lowercase().contains(q))
        }
    }

    /**
     * 对照 itemFromCatalog。安卓新入库默认充足，到期 = 现在 + 保质期天数。
     * 与桌面端的差异：目录入库 isCustom = false，只有自建条目为 true。
     */
    fun itemFromCatalog(fi: FoodItem, nowSec: Long): Item {
        val shelf = fi.shelfLifeDays?.takeIf { it > 0 }
        return Item(
            name = fi.name,
            category = fi.category,
            kind = ItemKind.of(fi.kind.ifEmpty { null }),
            quantityMode = QuantityMode.Granular,
            granularLevel = DefaultGranularLevel,
            storedAt = nowSec,
            shelfLifeDays = shelf,
            expireAt = shelf?.let { nowSec + it * DAY_SECONDS },
            storageLocation = StorageLocation.of(fi.storageLocation.ifEmpty { null }),
            introWhat = fi.introWhat,
            introHow = fi.introHow,
            introStore = fi.introStore,
            introTip = fi.introTip,
            isCustom = false,
        )
    }

    /** 数量大于 0 走精确模式，档位模式默认充足；保质期大于 0 时算到期。 */
    fun customItem(
        name: String,
        category: String,
        quantity: Double?,
        unit: String,
        shelfDays: Int?,
        location: StorageLocation,
        nowSec: Long,
    ): Item? {
        val n = name.trim()
        if (n.isEmpty()) return null
        val precise = quantity != null && quantity > 0
        val shelf = shelfDays?.takeIf { it > 0 }
        return Item(
            name = n,
            category = category.trim().ifEmpty { "未分类" },
            kind = ItemKind.Ingredient,
            quantityMode = if (precise) QuantityMode.Precise else QuantityMode.Granular,
            quantity = if (precise) quantity else null,
            unit = if (precise) unit.trim() else "",
            granularLevel = if (precise) GranularLevel.Unset else DefaultGranularLevel,
            storedAt = nowSec,
            shelfLifeDays = shelf,
            expireAt = shelf?.let { nowSec + it * DAY_SECONDS },
            storageLocation = location,
            isCustom = true,
        )
    }

    /**
     * 快调保存。与桌面端的差异：改了保质期时按入库时间重算到期，
     * 桌面端只存天数不动到期，临期判断会失真。
     */
    fun applyQuickEdit(
        it: Item,
        precise: Boolean,
        quantity: Double?,
        unit: String,
        level: GranularLevel,
        shelfDays: Int?,
        nowSec: Long,
    ): Item {
        var out = if (precise) {
            it.copy(quantityMode = QuantityMode.Precise, quantity = quantity ?: 0.0, unit = unit.trim())
        } else {
            it.copy(quantityMode = QuantityMode.Granular, quantity = null, granularLevel = level)
        }
        if (shelfDays != null && shelfDays > 0 && shelfDays != it.shelfLifeDays) {
            val base = it.storedAt ?: nowSec
            out = out.copy(shelfLifeDays = shelfDays, expireAt = base + shelfDays * DAY_SECONDS)
        }
        return out
    }

    fun applyStorageDates(it: Item, storedAt: Long?, shelfDays: Int?): Item {
        val days = shelfDays?.takeIf { it > 0 }
        return it.copy(
            storedAt = storedAt,
            shelfLifeDays = days,
            expireAt = if (storedAt != null && days != null) storedAt + days * DAY_SECONDS else null,
        )
    }

    /** 对照 pantryKindLabel */
    fun kindLabel(it: Item): String = when {
        it.kind == ItemKind.Seasoning -> "调料"
        zoneOf(it) == PantryZone.Staple -> "底料"
        else -> "生鲜"
    }

    /** 对照 zoneName */
    fun zoneName(it: Item): String = if (zoneOf(it) == PantryZone.Staple) "底料架" else "主菜区"

    /** 对照 storageLabel */
    fun storageLabel(l: StorageLocation): String = when (l) {
        StorageLocation.Fridge -> "冷藏"
        StorageLocation.Freezer -> "冷冻"
        StorageLocation.RoomTemp -> "常温"
    }

    private val mmdd: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")

    /** 对照 expiryLabel；已用完或没有到期日为 "" */
    fun expiryLabel(it: Item, nowSec: Long, zone: ZoneId = ZoneId.systemDefault(), showDate: Boolean = false): String {
        val exp = it.expireAt ?: return ""
        if (it.isDepleted) return ""
        if (exp <= nowSec) {
            val overdueDays = (nowSec - exp) / DAY_SECONDS
            return if (overdueDays > 0) "已过期 $overdueDays 天" else "已过期"
        }
        if (showDate) return mmdd.format(Instant.ofEpochSecond(exp).atZone(zone)) + " 到期"
        val days = (exp - nowSec) / DAY_SECONDS
        return when {
            days == 0L -> "今天到期"
            days <= 3 -> "还剩 $days 天"
            else -> mmdd.format(Instant.ofEpochSecond(exp).atZone(zone)) + " 到期"
        }
    }
}

/** 购物清单一行的来源 */
enum class ShoppingSource { Depleted, Manual, Schedule }

/** meal == null 表示常规补货，空字符串表示没有餐段的掌序菜。 */
data class ShoppingRow(
    val key: String,
    val line: ShoppingLine,
    val source: ShoppingSource,
    /** 仓库里对应的用完行，「已买回」时恢复它 */
    val itemId: Long? = null,
    val meal: String? = null,
)

object ShoppingRules {
    const val PREP_MARKER = "掌序"

    private data class Requirement(val name: String, val unit: String, val dishes: MutableSet<String>, var amount: Double)

    fun derive(
        items: List<Item>,
        extras: List<ShoppingLine>,
        schedule: List<ScheduleItem>,
        recipesById: Map<Long, Recipe>,
        matcher: MatcherService,
    ): List<ShoppingRow> {
        val available = items.filterNot { it.isDepleted }
        val inPantry = available.mapTo(hashSetOf()) { matcher.canonical(it.name) }
        val unknown = available.filter { it.quantityMode != QuantityMode.Precise || it.quantity == null }
            .mapTo(hashSetOf()) { matcher.canonical(it.name) }
        val remaining = mutableMapOf<Pair<String, String>, Double>()
        for (item in available) {
            val amount = item.quantity?.takeIf { it.isFinite() && it > 0 } ?: continue
            if (item.quantityMode != QuantityMode.Precise) continue
            val unit = StockUnits.scale(item.unit)
            val key = matcher.canonical(item.name) to unit.key
            remaining[key] = remaining.getOrDefault(key, 0.0) + amount * unit.factor
        }
        val requiredNames = hashSetOf<String>()
        val rows = mutableListOf<ShoppingRow>()
        for ((meal, queued) in ScheduleMeals.group(schedule)) {
            val recipes = queued.mapNotNull { recipesById[it.recipeId] }
            val portions = queued.associate { it.recipeId to it.servings }
            val requirements = linkedMapOf<Pair<String, String>, Requirement>()
            for (recipe in SchedulePlanner.scaleIngredients(recipes, portions)) {
                for (ingredient in recipe.ingredients) {
                    if (!ingredient.required || ingredient.seasoning) continue
                    val name = matcher.canonical(ingredient.name)
                    requiredNames += name
                    if (name in unknown) continue
                    val key = name to StockUnits.scale(ingredient.unit).key
                    val need = requirements.getOrPut(key) {
                        Requirement(ingredient.name, ingredient.unit, linkedSetOf(), 0.0)
                    }
                    need.dishes += recipe.name
                    val amount = ingredient.amount.takeIf { it.isFinite() && it > 0 } ?: continue
                    need.amount += StockUnits.convert(amount, ingredient.unit, need.unit) ?: 0.0
                }
            }
            for ((key, need) in requirements) {
                val unit = StockUnits.scale(need.unit)
                val stock = remaining.getOrDefault(key, 0.0)
                val required = need.amount * unit.factor
                val missing = (required - stock).coerceAtLeast(0.0)
                remaining[key] = (stock - required).coerceAtLeast(0.0)
                if (missing <= 0.0001 && (required > 0 || key.first in inPantry)) continue
                rows += ShoppingRow(
                    "meal:$meal:${key.first}:${key.second}",
                    ShoppingLine(need.name, missing / unit.factor, need.unit, need.dishes.joinToString("、"),
                        inPantry = false, depleted = false, fromPantry = false),
                    ShoppingSource.Schedule, meal = meal,
                )
            }
        }

        val shownNames = rows.mapTo(hashSetOf()) { matcher.canonical(it.line.name) }
        val restocks = hashSetOf<String>()
        for (item in items.filter { it.isDepleted }) {
            val name = matcher.canonical(item.name)
            if (name in inPantry || name in shownNames || !restocks.add(name)) continue
            rows += ShoppingRow("restock:$name",
                ShoppingLine(item.name, 0.0, "", "", inPantry = true, depleted = true, fromPantry = true),
                ShoppingSource.Depleted, item.id)
        }
        for (line in extras) {
            val name = matcher.canonical(line.name)
            if (line.recipe == PREP_MARKER && name in requiredNames) continue
            if (name !in inPantry && restocks.add(name)) {
                rows += ShoppingRow("restock:$name", line, ShoppingSource.Manual)
            }
        }
        return rows
    }

    /** 对照 addMissingToShopping：按规范名去重追加，返回新清单与新增数 */
    fun addMissing(
        extras: List<ShoppingLine>,
        missing: List<com.gij072858.foodbox.core.domain.Ingredient>,
        recipeName: String,
        matcher: MatcherService,
    ): Pair<List<ShoppingLine>, Int> {
        val existing = extras.mapTo(HashSet()) { matcher.canonical(it.name) }
        val out = extras.toMutableList()
        var added = 0
        for (ing in missing) {
            val key = matcher.canonical(ing.name)
            if (!existing.add(key)) continue
            out += ShoppingLine(ing.name, ing.amount, ing.unit, recipeName, inPantry = false, depleted = false, fromPantry = false)
            added++
        }
        return out to added
    }

    /** 来源短标：用完 / 手动；餐段信息由分组标题承载，不再给菜名加前缀 */
    fun sourceLabel(row: ShoppingRow): String = when (row.source) {
        ShoppingSource.Depleted -> "用完"
        ShoppingSource.Schedule -> ""
        ShoppingSource.Manual -> "手动"
    }
}
