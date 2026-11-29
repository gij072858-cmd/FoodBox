package com.gij072858.foodbox.core.service.pantry

import com.gij072858.foodbox.core.data.FoodBoxRepository
import com.gij072858.foodbox.core.domain.FoodItem
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.StarterPack
import com.gij072858.foodbox.core.domain.StorageLocation
import com.gij072858.foodbox.core.service.catalog.CatalogIndex
import com.gij072858.foodbox.core.service.matcher.MatcherService
import kotlinx.coroutines.flow.first

/**
 * 仓库写操作，对照 FoodBox-Go internal/app/pantry_data.go 的 addCatalogItem / addPack / 盘点 / 购物清单。
 * 读当前快照后再写，调用方在 IO 上调用。
 */
class PantryOps(
    private val repo: FoodBoxRepository,
    private val catalog: CatalogIndex,
    private val clock: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    enum class AddResult { Added, Restored, AlreadyOwned }

    /** 同名已用完的行直接恢复，同名在用的不重复添加 */
    suspend fun addFromCatalog(fi: FoodItem): AddResult {
        val same = repo.items().firstOrNull { it.name == fi.name }
        if (same != null) {
            if (same.isDepleted) {
                repo.setItemDepleted(same.id, false)
                return AddResult.Restored
            }
            return AddResult.AlreadyOwned
        }
        repo.createItem(PantryRules.itemFromCatalog(fi, clock()))
        return AddResult.Added
    }

    /** 只加常备底料；includeOptional 时连勾选的可选条目一起加；已在库（含用完）的跳过。返回新增数 */
    suspend fun addPack(pack: StarterPack, includeOptional: Boolean, picks: Set<String>): Int {
        val owned = repo.items().mapTo(HashSet()) { it.name }
        val names = pack.core.toMutableList()
        if (includeOptional) names += pack.optional.filter { it in picks }
        val now = clock()
        val toAdd = names.mapNotNull { name ->
            if (!owned.add(name)) return@mapNotNull null
            catalog.byName(name)?.let { PantryRules.itemFromCatalog(it, now) }
        }
        repo.createItems(toAdd)
        return toAdd.size
    }

    /** 盘点：「还有」不写库，「用完」标记用完 */
    suspend fun reconcile(itemId: Long, stillHas: Boolean) {
        if (!stillHas) repo.setItemDepleted(itemId, true)
    }

    /** 加一条手动清单项；同名已在清单时不重复，返回是否新增 */
    suspend fun addExtra(name: String): Boolean {
        val n = name.trim()
        if (n.isEmpty()) return false
        val extras = repo.observeShoppingExtras().first()
        if (extras.any { it.name == n }) return false
        repo.setShoppingExtras(
            extras + com.gij072858.foodbox.core.domain.ShoppingLine(n, 0.0, "", "", false, false, false),
        )
        return true
    }

    /**
     * 「已买回」：用完项恢复；目录里有的入库；手动项不在目录的从清单移除。
     * 掌序缺口不在目录时以自建条目入库，否则这一行无法消失。
     */
    suspend fun markBought(row: ShoppingRow, matcher: MatcherService? = null) = repo.transaction {
        when {
            row.source == ShoppingSource.Schedule -> buyForMeal(row, requireNotNull(matcher))
            row.source == ShoppingSource.Depleted && row.itemId != null -> repo.setItemDepleted(row.itemId, false)
            else -> {
                val fi = catalog.byName(row.line.name)
                if (fi != null) {
                    addFromCatalog(fi)
                }
                dropExtra(row.line.name)
            }
        }
    }

    private suspend fun buyForMeal(row: ShoppingRow, matcher: MatcherService) {
        val items = repo.items()
        val schedule = repo.scheduleItems()
        val recipes = schedule.mapNotNull { repo.recipe(it.recipeId) }.associateBy { it.id }
        val extras = repo.observeShoppingExtras().first()
        val name = matcher.canonical(row.line.name)
        val fresh = ShoppingRules.derive(items, extras, schedule, recipes, matcher)
            .firstOrNull { it.key == row.key }?.line ?: return
        val same = items.filter { matcher.canonical(it.name) == name }
        val precise = fresh.needed > 0
        val refill = same.firstOrNull {
            !it.isDepleted && it.quantityMode == QuantityMode.Precise &&
                StockUnits.convert(fresh.needed, fresh.unit, it.unit) != null
        } ?: same.firstOrNull { it.isDepleted }
        val item = refill ?: catalog.byName(fresh.name)?.let { PantryRules.itemFromCatalog(it, clock()) }
            ?: PantryRules.customItem(fresh.name, "", null, "", null, StorageLocation.Fridge, clock())
            ?: return
        val add = StockUnits.convert(fresh.needed, fresh.unit, item.unit)
        val merge = precise && !item.isDepleted && item.quantityMode == QuantityMode.Precise && add != null
        val updated = item.copy(
            quantityMode = if (precise) QuantityMode.Precise else QuantityMode.Granular,
            quantity = if (merge) (item.quantity ?: 0.0) + requireNotNull(add) else fresh.needed.takeIf { precise },
            unit = if (merge) item.unit else fresh.unit,
            granularLevel = if (refill == null) item.granularLevel else GranularLevel.Some,
            isDepleted = false,
        )
        if (refill == null) repo.createItem(updated) else repo.updateItem(updated)
        val kept = extras.filterNot { it.recipe == ShoppingRules.PREP_MARKER && matcher.canonical(it.name) == name }
        if (kept.size != extras.size) repo.setShoppingExtras(kept)
    }

    suspend fun dropExtra(name: String) {
        val extras = repo.observeShoppingExtras().first()
        val kept = extras.filterNot { it.name == name }
        if (kept.size != extras.size) repo.setShoppingExtras(kept)
    }
}
