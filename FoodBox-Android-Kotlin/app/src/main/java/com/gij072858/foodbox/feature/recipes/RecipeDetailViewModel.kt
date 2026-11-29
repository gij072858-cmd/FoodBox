package com.gij072858.foodbox.feature.recipes

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.domain.Difficulty
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.Resources
import com.gij072858.foodbox.core.domain.trimFloat
import com.gij072858.foodbox.core.service.nutrition.DishNutrition
import com.gij072858.foodbox.core.service.season.SeasonService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

@Immutable
data class IngredientLine(
    val name: String,
    val amount: String,
    /** null 表示关闭仓库，不显示有 / 缺 */
    val have: Boolean?,
    val optional: Boolean,
    /** 食材内置图；无图不占位 */
    val image: String? = null,
)

@Immutable
data class StepLine(
    val index: Int,
    val text: String,
    val minutes: String,
    val cue: String,
    val resources: List<String>,
)

@Immutable
data class RecipeDetail(
    val recipe: Recipe,
    /** 顶部照片：与列表同一套取图规则，保证共享元素同图 */
    val heroImage: String?,
    /** 菜系或类型名，强调色小字 */
    val label: String,
    /** 耗时 · 份数 · 难度 */
    val meta: String,
    val season: String,
    val inSeason: Boolean,
    val nutrition: DishNutrition?,
    val requiredHave: Int,
    val requiredTotal: Int,
    val lines: List<IngredientLine>,
    val steps: List<StepLine>,
    val missing: List<Ingredient>,
    val sourceUrl: String,
    val videoSupported: Boolean,
    val favorite: Boolean,
    val inSchedule: Boolean,
    val pantryOff: Boolean,
)

/** 详情派生：菜式、库存、营养、收藏、掌序任一变化时在后台重算 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecipeDetailViewModel(private val app: FoodBoxApp, private val id: Long) : ViewModel() {
    private val kitchen = app.kitchen

    val detail: StateFlow<RecipeDetail?> = combine(
        combine(kitchen.recipesById, kitchen.items, kitchen.prefs) { r, i, p -> Triple(r[id], i.orEmpty(), p.pantryOff) },
        combine(kitchen.nutrition, kitchen.profile, kitchen.schedule) { n, pr, s ->
            Triple(n[id], id in pr.favoriteRecipes, s.any { it.recipeId == id })
        },
    ) { a, b -> a to b }
        .mapLatest { (a, b) ->
            val (rec, items, pantryOff) = a
            val (nut, fav, queued) = b
            if (rec == null) return@mapLatest null
            val matcher = kitchen.matcher
            val stock = matcher.stockSet(items)
            val result = matcher.matchWithStock(rec, stock)
            val required = rec.ingredients.filter { it.required }
            val lines = rec.ingredients.map { ing ->
                IngredientLine(
                    name = ing.name,
                    amount = amountText(ing),
                    have = if (pantryOff) null else matcher.canonical(ing.name) in stock,
                    optional = !ing.required,
                    image = app.images.itemImage(ing.name),
                )
            }
            val month = SeasonService.currentMonth()
            val marked = SeasonService.marked(rec.seasonMonths)
            val url = rec.source?.url.orEmpty()
            RecipeDetail(
                recipe = rec,
                heroImage = RecipesViewModel.dishImage(app.images, rec),
                label = rec.region.ifEmpty { rec.cuisine },
                meta = metaText(rec),
                season = if (marked) SeasonService.label(rec.seasonMonths) else "",
                inSeason = marked && SeasonService.inSeason(rec.seasonMonths, month),
                nutrition = nut,
                requiredHave = required.count { matcher.canonical(it.name) in stock },
                requiredTotal = required.size,
                lines = lines,
                steps = rec.steps.mapIndexed { i, st ->
                    StepLine(
                        index = i + 1,
                        text = st.instruction,
                        minutes = st.durationMinutes?.let { trimFloat(it) + " 分钟" }.orEmpty(),
                        cue = st.completionCue,
                        resources = st.resources.mapNotNull { resourceLabel(it) },
                    )
                },
                missing = if (pantryOff) emptyList() else result.missing,
                sourceUrl = url,
                videoSupported = url.isNotEmpty() && app.videoProxy.supported(url),
                favorite = fav,
                inSchedule = queued,
                pantryOff = pantryOff,
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        /** 0 表示适量 */
        fun amountText(ing: Ingredient): String = when {
            ing.amount > 0 && ing.unit.isNotEmpty() -> trimFloat(ing.amount) + " " + ing.unit
            ing.amount > 0 -> trimFloat(ing.amount)
            ing.unit.isNotEmpty() -> ing.unit
            else -> "适量"
        }

        fun metaText(rec: Recipe): String {
            val parts = ArrayList<String>(3)
            if (rec.durationText.isNotEmpty()) parts += rec.durationText
            if (rec.baseServings > 0) parts += "${rec.baseServings} 人份"
            parts += difficultyLabel(rec.difficulty)
            return parts.joinToString(" · ")
        }

        /** 对照 m3_recipe_editor.go 的难度分段 */
        fun difficultyLabel(d: Difficulty): String = when (d) {
            Difficulty.Easy -> "简单"
            Difficulty.Medium -> "中等"
            Difficulty.Hard -> "困难"
        }

        /** 对照 m3_recipe_editor.go resourceOptions */
        val resourceOptions: List<Pair<String, String>> = listOf(
            Resources.STOVE to "灶台",
            Resources.BOARD to "案板",
            Resources.HAND to "手工",
            Resources.WAITING to "等待",
        )

        fun resourceLabel(key: String): String? = resourceOptions.firstOrNull { it.first == key }?.second
    }
}
