package com.gij072858.foodbox.feature.recipes

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.data.ImageManifest
import com.gij072858.foodbox.core.design.DishTone
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.trimFloat
import com.gij072858.foodbox.core.service.matcher.MatchResult
import com.gij072858.foodbox.core.service.matcher.MatchStatus
import com.gij072858.foodbox.core.service.nutrition.DishNutrition
import com.gij072858.foodbox.core.service.pantry.ShoppingRules
import com.gij072858.foodbox.core.service.recipe.RecipeQuery
import com.gij072858.foodbox.core.service.recipe.RecipeRules
import com.gij072858.foodbox.core.service.recipe.RecipeSort
import com.gij072858.foodbox.core.service.season.SeasonService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 菜式列表一行；文本与微标在后台拼好 */
@Immutable
data class RecipeRow(
    val id: Long,
    val name: String,
    /** 菜系 · N分钟 · N kcal */
    val meta: String,
    /** 菜系或类型名，单独着强调色 */
    val label: String,
    /** N 分钟 · N kcal */
    val facts: String,
    val tone: DishTone,
    /** 列表与详情共用的照片：成品图 → 必需食材图 → 主料封面 → 菜系封面 */
    val image: String?,
    /** 「能做」或「差 N」；差太多与关闭仓库时为空 */
    val badge: String,
    val canCook: Boolean,
    val favorite: Boolean,
)

@Immutable
data class RecipeFacets(
    val mains: List<String> = emptyList(),
    val regions: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    /** 主料 -> 封面图 */
    val mainImages: Map<String, String> = emptyMap(),
)

@Immutable
data class RecipeListState(
    val rows: List<RecipeRow> = emptyList(),
    val byAvailability: Map<MatchStatus, List<RecipeRow>> = emptyMap(),
    val loaded: Boolean = false,
    val pantryOff: Boolean = false,
    val canCook: Int = 0,
    val almost: Int = 0,
    val farAway: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class RecipesViewModel(private val app: FoodBoxApp) : ViewModel() {
    private val kitchen = app.kitchen
    private val repo = app.repository
    private val started = SharingStarted.WhileSubscribed(5_000)

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    val query = MutableStateFlow(RecipeQuery())

    /** 筛选浮窗的草稿；点「查看」才写回 [query]，null 表示浮窗未打开 */
    val draft = MutableStateFlow<RecipeQuery?>(null)

    /** 当前月份；进入页面时取一次，跨月不实时刷新 */
    val month = SeasonService.currentMonth()

    private val recipes = kitchen.recipes.filterNotNull()

    private val favorites: StateFlow<Set<Long>> = kitchen.profile
        .map { it.favoriteRecipes.toSet() }
        .stateIn(viewModelScope, started, emptySet())

    private val listQuery = query.map { it.copy(avail = null) }.distinctUntilChanged()

    val list: StateFlow<RecipeListState> =
        combine(recipes, listQuery, kitchen.matches, kitchen.nutrition, kitchen.prefs) { r, q, m, n, p ->
            Inputs(r, q, m, n, p.pantryOff)
        }
            .combine(favorites) { inputs, fav -> inputs to fav }
            .mapLatest { (i, fav) ->
                val shown = RecipeRules.apply(i.recipes, i.query, i.matches, i.nutrition, i.pantryOff, month)
                var can = 0
                var almost = 0
                var far = 0
                if (!i.pantryOff) {
                    for (res in i.matches.values) {
                        when (res.status) {
                            MatchStatus.CanCook -> can++
                            MatchStatus.Almost -> almost++
                            MatchStatus.FarAway -> far++
                        }
                    }
                }
                val byAvailability = mutableMapOf<MatchStatus, MutableList<RecipeRow>>()
                val rows = shown.map { recipe ->
                    val match = i.matches[recipe.id]
                    val row = row(recipe, match, i.nutrition[recipe.id], i.pantryOff, recipe.id in fav, dishImage(app.images, recipe))
                    if (!i.pantryOff && match != null) byAvailability.getOrPut(match.status) { mutableListOf() }.add(row)
                    row
                }
                RecipeListState(
                    rows = rows,
                    byAvailability = byAvailability,
                    loaded = true,
                    pantryOff = i.pantryOff,
                    canCook = can,
                    almost = almost,
                    farAway = far,
                )
            }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, started, RecipeListState())

    val facets: StateFlow<RecipeFacets> = recipes
        .map { r ->
            val mains = RecipeRules.facet(r) { it.mainCategory }
            RecipeFacets(
                mains = mains,
                regions = RecipeRules.facet(r) { it.region },
                types = RecipeRules.facet(r) { it.cuisine },
                mainImages = buildMap { for (m in mains) app.images.categoryImage(m)?.let { put(m, it) } },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, started, RecipeFacets())

    /** 草稿条件下会显示多少道；排序不影响数量 */
    val draftCount: StateFlow<Int> =
        combine(recipes, draft, kitchen.matches, kitchen.nutrition, kitchen.prefs) { r, d, m, n, p ->
            if (d == null) 0 else RecipeRules.apply(r, d.copy(sort = RecipeSort.Default), m, n, p.pantryOff, month).size
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, started, 0)

    fun openDraft() {
        draft.value = query.value
    }

    fun commitDraft() {
        draft.value?.let { query.value = it }
        draft.value = null
    }

    // ---- 写操作

    fun addToSchedule(id: Long) = launchIo {
        _events.send(if (repo.addScheduleItem(id)) "已加入掌序" else "已在掌序")
    }

    /** 详情页加号：未在掌序则加入，已在则移出 */
    fun toggleSchedule(id: Long) = launchIo {
        if (repo.addScheduleItem(id)) {
            _events.send("已加入掌序")
        } else {
            repo.removeScheduleItem(id)
            _events.send("已移出掌序")
        }
    }

    fun toggleFavorite(id: Long) = launchIo {
        val current = kitchen.profile.first().favoriteRecipes
        val next = if (id in current) current - id else current + id
        repo.setFavoriteRecipeIds(next)
        _events.send(if (id in current) "已取消收藏" else "已收藏")
    }

    fun delete(id: Long, onDone: () -> Unit) = launchIo {
        repo.deleteRecipe(id)
        withContext(Dispatchers.Main) { onDone() }
        _events.send("已删除")
    }

    /** 缺口入清单：只加必需缺口，按规范名去重 */
    fun addMissingToShopping(rec: Recipe, missing: List<com.gij072858.foodbox.core.domain.Ingredient>) = launchIo {
        val extras = repo.observeShoppingExtras().first()
        val (next, added) = ShoppingRules.addMissing(extras, missing, rec.name, kitchen.matcher)
        if (added > 0) repo.setShoppingExtras(next)
        _events.send(if (added == 0) "已在清单" else "已加入 $added 样")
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

    private data class Inputs(
        val recipes: List<Recipe>,
        val query: RecipeQuery,
        val matches: Map<Long, MatchResult>,
        val nutrition: Map<Long, DishNutrition>,
        val pantryOff: Boolean,
    )

    companion object {
        /** 菜式照片：内置成品图 → 首个有图的必需食材 → 主料封面 → 任意食材 → 菜系 / 类型封面 */
        fun dishImage(images: ImageManifest, r: Recipe): String? {
            images.recipeImage(r.name)?.let { return it }
            val required = r.ingredients.filter { it.required && !it.seasoning }.map { it.name }
            return images.firstImage(required)
                ?: images.categoryImage(r.mainCategory)
                ?: images.firstImage(r.ingredients.filter { !it.seasoning }.map { it.name })
                ?: images.categoryImage(r.region)
                ?: images.categoryImage(r.cuisine)
        }

        internal fun row(
            r: Recipe,
            m: MatchResult?,
            n: DishNutrition?,
            pantryOff: Boolean,
            favorite: Boolean,
            image: String? = null,
        ): RecipeRow {
            val parts = ArrayList<String>(3)
            val label = r.region.ifEmpty { r.cuisine }
            if (label.isNotEmpty()) parts += label
            val facts = ArrayList<String>(2)
            r.durationMinutes?.let { facts += trimFloat(it) + " 分钟" }
            val kcal = n?.nutrients?.takeIf { it.hasData }?.kcal
            if (kcal != null) facts += "${kcal.roundToInt()} kcal"
            parts += facts
            val badge = when {
                pantryOff || m == null -> ""
                m.status == MatchStatus.CanCook -> "能做"
                m.status == MatchStatus.Almost -> "差 ${m.missing.size}"
                else -> ""
            }
            return RecipeRow(
                id = r.id,
                name = r.name,
                meta = parts.joinToString(" · "),
                label = label,
                facts = facts.joinToString(" · "),
                tone = DishTone.of(r.mainCategory),
                image = image,
                badge = badge,
                canCook = m?.status == MatchStatus.CanCook && !pantryOff,
                favorite = favorite,
            )
        }
    }
}
