package com.gij072858.foodbox.feature.pantry

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.design.forDisplay
import com.gij072858.foodbox.core.domain.DefaultProfileNickname
import com.gij072858.foodbox.core.domain.FoodItem
import com.gij072858.foodbox.core.domain.GranularLevel
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.QuantityMode
import com.gij072858.foodbox.core.domain.StarterPack
import com.gij072858.foodbox.core.domain.StorageLocation
import com.gij072858.foodbox.core.domain.remainingText
import com.gij072858.foodbox.core.domain.trimFloat
import com.gij072858.foodbox.core.service.pantry.PantryFilter
import com.gij072858.foodbox.core.service.pantry.PantryOps
import com.gij072858.foodbox.core.service.pantry.PantryRules
import com.gij072858.foodbox.core.service.pantry.ShoppingRow
import com.gij072858.foodbox.core.service.pantry.ShoppingRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

/** 仓库一行；文本在后台拼好，页面只读 */
@Immutable
data class ItemRow(
    val id: Long,
    val name: String,
    val remaining: String,
    val level: GranularLevel?,
    /** 到期日或过期提示，空串不显示 */
    val expiry: String,
    val image: String?,
    val depleted: Boolean,
    val expiryFilter: PantryFilter?,
)

@Immutable
data class PantryHeader(
    val greeting: String,
    val inStock: Int,
    val expiring: Int,
    val expired: Int,
    /** 临期条最多 3 个 */
    val expiringRows: List<ItemRow>,
)

/** 目录一行 */
@Immutable
data class CatalogRow(
    val name: String,
    val category: String,
    val image: String?,
    /** 已在库且未用完 */
    val owned: Boolean,
    /** 在库时对应的仓库条目，点行尾勾打开它的详情 */
    val itemId: Long? = null,
)

@Immutable
data class CatalogSection(val name: String, val rows: List<CatalogRow>)

@Immutable
data class ShoppingItemRow(val row: ShoppingRow, val label: String, val amount: String)

/** 空仓库的两张拼贴卡：各取 4 张图 + 真实数量 */
@Immutable
data class EmptyCovers(
    val starter: List<String>,
    val starterCount: Int,
    val catalog: List<String>,
    val catalogCount: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PantryViewModel(private val app: FoodBoxApp) : ViewModel() {
    private val kitchen = app.kitchen
    private val repo = app.repository
    private val ops: PantryOps get() = app.pantryOps
    private val started = SharingStarted.WhileSubscribed(5_000)

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    val filter = MutableStateFlow(PantryFilter.All)
    val query = MutableStateFlow("")
    val catalogQuery = MutableStateFlow("")

    val inventory = kitchen.items
    private val itemsReady = inventory.filterNotNull()
    private val expiryClock = flow {
        while (true) {
            emit(nowSec())
            delay(60_000)
        }
    }.stateIn(viewModelScope, started, nowSec())

    val header: StateFlow<PantryHeader> =
        combine(itemsReady, expiryClock, kitchen.profile) { items, now, profile ->
            val expiring = items.filter { PantryRules.expiryFilter(it, now) == PantryFilter.Expiring }
            val greeting = greeting(LocalTime.now().hour)
            val nickname = profile.nickname.forDisplay()
            PantryHeader(
                greeting = if (nickname.isBlank() || nickname == DefaultProfileNickname) greeting else "$greeting，$nickname",
                inStock = items.count { !it.isDepleted },
                expiring = expiring.size,
                expired = items.count { PantryRules.expiryFilter(it, now) == PantryFilter.Expired },
                expiringRows = expiring.take(3).map { row(it, now) },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, started, PantryHeader(greeting(LocalTime.now().hour), 0, 0, 0, emptyList()))

    /** 搜索后一次生成各分段，切换时直接显示对应列表。 */
    val rowsByFilter: StateFlow<Map<PantryFilter, List<ItemRow>>> =
        combine(itemsReady, query, expiryClock) { items, q, now ->
            val rows = PantryRules.filter(items, PantryFilter.All, q, now).map { row(it, now) }
            val (depleted, inUse) = rows.partition(ItemRow::depleted)
            mapOf(
                PantryFilter.All to rows,
                PantryFilter.InUse to inUse,
                PantryFilter.Depleted to depleted,
                PantryFilter.Expiring to rows.filter { it.expiryFilter == PantryFilter.Expiring },
                PantryFilter.Expired to rows.filter { it.expiryFilter == PantryFilter.Expired },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, started, emptyMap())

    /** 盘点只列未用完的 */
    val reconcileRows: StateFlow<List<ItemRow>> = itemsReady
        .map { items ->
            val now = nowSec()
            items.filter { !it.isDepleted }.map { row(it, now) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, started, emptyList())

    val catalogSections: StateFlow<List<CatalogSection>> =
        combine(itemsReady, catalogQuery) { items, q -> items to q }
            .mapLatest { (items, q) ->
                val owned = items.filter { !it.isDepleted }.associate { it.name to it.id }
                app.catalog.search(q)
                    .groupBy { it.category.ifEmpty { "未分类" } }
                    .map { (cat, list) -> CatalogSection(cat, list.map { catalogRow(it, owned) }) }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, started, emptyList())

    val packs: StateFlow<List<StarterPack>> = itemsReady
        .map { app.catalog.packs }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, started, emptyList())

    /** 空态拼贴：新手包取首个模板里有图的 4 样，目录取 4 张主料封面；只算一次 */
    val emptyCovers: StateFlow<EmptyCovers> = itemsReady
        .map { app.catalog }
        .map { catalog ->
            val starter = catalog.packs.asSequence()
                .flatMap { it.core.asSequence() }
                .mapNotNull { app.images.itemImage(it) }
                .distinct()
                .take(4)
                .toList()
            val covers = listOf("猪肉", "蔬菜", "鱼类", "蛋类").mapNotNull { app.images.categoryImage(it) }
            EmptyCovers(starter, catalog.packs.size, covers, catalog.size)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, started, EmptyCovers(emptyList(), 0, emptyList(), 0))

    /** 仓库已有的名字（含用完），新手包据此跳过 */
    val ownedNames: StateFlow<Set<String>> = itemsReady
        .map { items -> items.mapTo(HashSet()) { it.name } as Set<String> }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, started, emptySet())

    val shopping: StateFlow<List<ShoppingItemRow>> =
        combine(itemsReady, kitchen.shoppingExtras, kitchen.schedule, kitchen.recipesById, kitchen.prefs) { i, e, s, r, p ->
            if (p.pantryOff) emptyList() else ShoppingRules.derive(i, e, s, r, kitchen.matcher)
        }
            .map { list ->
                list.map { r ->
                    val amount = when {
                        r.line.needed <= 0 -> ""
                        r.line.unit.isEmpty() -> trimFloat(r.line.needed)
                        else -> trimFloat(r.line.needed) + " " + r.line.unit
                    }
                    ShoppingItemRow(r, ShoppingRules.sourceLabel(r), amount)
                }
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, started, emptyList())

    /** 已勾选「已买回」但还没离开页面：行先留着，离开时统一入库 */
    val checked = MutableStateFlow<List<ShoppingItemRow>>(emptyList())

    fun toggleChecked(row: ShoppingItemRow) {
        checked.value = checked.value.let { list ->
            if (list.any { it.row.key == row.row.key }) list.filterNot { it.row.key == row.row.key }
            else list + row
        }
    }

    fun commitChecked() {
        val rows = checked.value
        checked.value = emptyList()
        if (rows.isEmpty()) return
        launchIo { rows.forEach { ops.markBought(it.row, kitchen.matcher) } }
    }

    // ---- 写操作；全部在 IO 上

    fun setDepleted(id: Long, depleted: Boolean) = launchIo { repo.setItemDepleted(id, depleted) }

    fun remove(id: Long) = launchIo {
        repo.deleteItem(id)
        _events.send("已移出")
    }

    fun reconcile(id: Long, stillHas: Boolean) = launchIo { ops.reconcile(id, stillHas) }

    fun addFromCatalog(name: String) = launchIo {
        val fi = app.catalog.byName(name) ?: return@launchIo
        val msg = when (ops.addFromCatalog(fi)) {
            PantryOps.AddResult.Added -> "已入库"
            PantryOps.AddResult.Restored -> "已恢复"
            PantryOps.AddResult.AlreadyOwned -> "已在库"
        }
        _events.send(msg)
    }

    fun addPack(pack: StarterPack, includeOptional: Boolean, picks: Set<String>) = launchIo {
        val n = ops.addPack(pack, includeOptional, picks)
        _events.send(if (n == 0) "都已在库" else "已加入 $n 样")
    }

    fun addCustom(
        name: String,
        category: String,
        quantity: Double?,
        unit: String,
        shelfDays: Int?,
        location: StorageLocation,
        level: GranularLevel = PantryRules.DefaultGranularLevel,
    ) = launchIo {
        val built = PantryRules.customItem(name, category, quantity, unit, shelfDays, location, nowSec())
        if (built == null) {
            _events.send("名称必填")
            return@launchIo
        }
        val it = if (built.quantityMode == QuantityMode.Granular) built.copy(granularLevel = level) else built
        repo.createItem(it)
        _events.send("已入库")
    }

    /** 自建表单的分类候选：目录里出现过的分类 */
    val catalogCategories: List<String> by lazy {
        app.catalog.items.asSequence().map { it.category }.filter { it.isNotEmpty() }.distinct().toList()
    }

    /** 自建时按名字在目录里找同名或近似的，最多 3 个，引导直接从目录加 */
    fun catalogMatches(q: String): List<String> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        return app.catalog.search(t).asSequence().map { it.name }.take(3).toList()
    }

    /** 任意名字的内置图 */
    fun imageOf(name: String): String? = app.images.itemImage(name)

    /** 新手包按用户勾选入库：只加目录里有、且仓库里还没有的 */
    fun addNames(names: Collection<String>) = launchIo {
        val owned = repo.items().mapTo(HashSet()) { it.name }
        val now = nowSec()
        val toAdd = names.filter { owned.add(it) }
            .mapNotNull { n -> app.catalog.byName(n)?.let { PantryRules.itemFromCatalog(it, now) } }
        repo.createItems(toAdd)
        _events.send(if (toAdd.isEmpty()) "都已在库" else "已加入 ${toAdd.size} 样")
    }

    /** 精确模式步进：步长 1，不低于 0 */
    fun stepQuantity(id: Long, delta: Double) = editItem(id) { item ->
        val q = ((item.quantity ?: 0.0) + delta).coerceAtLeast(0.0)
        item.copy(quantityMode = QuantityMode.Precise, quantity = q)
    }

    fun setQuantityById(id: Long, q: Double) = editItem(id) { item ->
        item.copy(quantityMode = QuantityMode.Precise, quantity = q.coerceAtLeast(0.0))
    }

    fun setLevel(id: Long, level: GranularLevel) = editItem(id) { item ->
        PantryRules.applyQuickEdit(item, false, null, "", level, null, nowSec())
    }

    fun setMode(id: Long, precise: Boolean) = editItem(id) { item ->
        if (precise) {
            PantryRules.applyQuickEdit(item, true, item.quantity ?: 1.0, item.unit, item.granularLevel, null, nowSec())
        } else {
            val level = if (item.granularLevel == GranularLevel.Unset) PantryRules.DefaultGranularLevel else item.granularLevel
            PantryRules.applyQuickEdit(item, false, null, "", level, null, nowSec())
        }
    }

    fun setStorageDates(id: Long, storedAt: Long?, shelfDays: Int?) = editItem(id) { item ->
        PantryRules.applyStorageDates(item, storedAt, shelfDays)
    }

    private fun editItem(id: Long, edit: (Item) -> Item) = launchIo { repo.editItem(id, edit) }

    fun markBought(row: ShoppingRow) = launchIo { ops.markBought(row, kitchen.matcher) }

    fun addExtra(name: String) = launchIo {
        if (!ops.addExtra(name)) _events.send("已在清单")
    }

    fun dropExtra(name: String) {
        // 删掉的行不该再被勾选带走
        checked.value = checked.value.filterNot { it.row.line.name == name }
        launchIo { ops.dropExtra(name) }
    }

    private fun launchIo(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: Exception) {
                _events.send(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** 自带图优先，其次内置图；内置清单已在后台首次读取 */
    fun imageFor(item: Item): String? = item.imagePath.ifEmpty { null } ?: app.images.itemImage(item.name)

    private fun row(it: Item, now: Long): ItemRow = ItemRow(
        id = it.id,
        name = it.name,
        remaining = it.remainingText().trim(),
        level = if (it.isDepleted || (it.quantityMode == QuantityMode.Precise && it.quantity != null)) null
            else it.granularLevel,
        expiry = PantryRules.expiryLabel(it, now, showDate = true),
        image = it.imagePath.ifEmpty { null } ?: app.images.itemImage(it.name),
        depleted = it.isDepleted,
        expiryFilter = PantryRules.expiryFilter(it, now),
    )

    private fun catalogRow(fi: FoodItem, owned: Map<String, Long>) = CatalogRow(
        name = fi.name,
        category = fi.category,
        image = app.images.itemImage(fi.name),
        owned = fi.name in owned,
        itemId = owned[fi.name],
    )

    private fun nowSec(): Long = System.currentTimeMillis() / 1000

    companion object {
        /** 对照 pantry_views.go dayGreeting */
        fun greeting(hour: Int): String = when {
            hour < 5 -> "夜深了"
            hour < 11 -> "早上好"
            hour < 14 -> "中午好"
            hour < 18 -> "下午好"
            else -> "晚上好"
        }
    }
}
