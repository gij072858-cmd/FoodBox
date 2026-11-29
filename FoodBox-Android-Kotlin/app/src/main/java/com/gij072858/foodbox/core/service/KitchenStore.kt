package com.gij072858.foodbox.core.service

import com.gij072858.foodbox.core.data.FoodBoxRepository
import com.gij072858.foodbox.core.data.prefs.PrefsStore
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.core.domain.Profile
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.ScheduleItem
import com.gij072858.foodbox.core.domain.ShoppingLine
import com.gij072858.foodbox.core.service.matcher.MatchResult
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.nutrition.DishNutrition
import com.gij072858.foodbox.core.service.nutrition.NutritionCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * App 级派生数据：菜式快照、仓库快照、匹配结果与营养表。
 * 对照桌面端 setRecipes / setItems：数据变更时在后台一次算完，页面只读结果，重组期间不做匹配与估算。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class KitchenStore(
    repo: FoodBoxRepository,
    prefsStore: PrefsStore,
    private val matcherOf: () -> MatcherService,
    nutritionOf: () -> NutritionCatalog,
    scope: CoroutineScope,
) {
    private val started = SharingStarted.WhileSubscribed(5_000)

    /** null 表示尚未读到 */
    val recipes: StateFlow<List<Recipe>?> =
        repo.observeRecipesFull().flowOn(Dispatchers.IO).stateIn(scope, started, null)

    val recipesById: StateFlow<Map<Long, Recipe>> = recipes.filterNotNull()
        .map { list -> list.associateBy { it.id } }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, started, emptyMap())

    /** null 表示尚未读到；顺序与桌面端 ListItems 一致 */
    val items: StateFlow<List<Item>?> =
        repo.observeItems().flowOn(Dispatchers.IO).stateIn(scope, started, null)

    val schedule: StateFlow<List<ScheduleItem>> =
        repo.observeSchedule().flowOn(Dispatchers.IO).stateIn(scope, started, emptyList())

    val profile: StateFlow<Profile> =
        repo.observeProfile().flowOn(Dispatchers.IO).stateIn(scope, started, Profile())

    val prefs: StateFlow<Prefs> = prefsStore.prefs.stateIn(scope, started, Prefs())

    val shoppingExtras: StateFlow<List<ShoppingLine>> =
        repo.observeShoppingExtras().flowOn(Dispatchers.IO).stateIn(scope, started, emptyList())

    /** 菜式快照变化时整表重算，与桌面端 clearDishNutCache 同一时机 */
    val nutrition: StateFlow<Map<Long, DishNutrition>> = recipes.filterNotNull()
        .mapLatest { list ->
            val catalog = nutritionOf()
            val out = HashMap<Long, DishNutrition>(list.size * 2)
            for (r in list) out[r.id] = catalog.dish(r)
            out as Map<Long, DishNutrition>
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, started, emptyMap())

    /** 对照 computeRecipeMatches：关闭仓库时清空 */
    val matches: StateFlow<Map<Long, MatchResult>> =
        combine(recipes.filterNotNull(), items.filterNotNull(), prefs) { r, i, p -> Triple(r, i, p.pantryOff) }
            .mapLatest { (r, i, off) -> if (off) emptyMap() else matcherOf().matchAll(r, i) }
            .flowOn(Dispatchers.Default)
            .stateIn(scope, started, emptyMap())

    /** 首次访问在调用方线程解析别名表，调用方放在 Default / IO 上 */
    val matcher: MatcherService get() = matcherOf()
}
