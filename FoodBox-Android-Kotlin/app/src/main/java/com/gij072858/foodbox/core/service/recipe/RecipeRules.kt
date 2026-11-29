package com.gij072858.foodbox.core.service.recipe

import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.service.matcher.MatchResult
import com.gij072858.foodbox.core.service.matcher.MatchStatus
import com.gij072858.foodbox.core.service.nutrition.DishNutrition
import com.gij072858.foodbox.core.service.season.SeasonService

// 对照 FoodBox-Go internal/app/recipes_views.go recomputeRecipeView 与 recipeMatches

/** 排序四档，序号与桌面端 sortFilter 一致 */
enum class RecipeSort(val label: String) {
    Default("默认"),
    Fastest("最快"),
    Newest("最新"),
    Kcal("热量"),
}

/** 列表筛选条件；空串表示不限 */
data class RecipeQuery(
    val text: String = "",
    val main: String = "",
    val region: String = "",
    val type: String = "",
    /** null 为全部；pantryOff 时忽略 */
    val avail: MatchStatus? = null,
    val seasonOnly: Boolean = false,
    val sort: RecipeSort = RecipeSort.Default,
)

object RecipeRules {

    /** 名称、主料、地域、菜系、简介和全部食材名，子串匹配，不区分大小写 */
    fun matches(r: Recipe, q: String): Boolean {
        if (r.name.lowercase().contains(q)) return true
        if (r.mainCategory.lowercase().contains(q)) return true
        if (r.region.lowercase().contains(q)) return true
        if (r.cuisine.lowercase().contains(q)) return true
        if (r.intro.lowercase().contains(q)) return true
        return r.ingredients.any { it.name.lowercase().contains(q) }
    }

    /** 「当季」= 有真正的时令窗口且当前月份在内 */
    fun seasonMatch(r: Recipe, month: Int): Boolean =
        SeasonService.marked(r.seasonMonths) && SeasonService.inSeason(r.seasonMonths, month)

    /** 没有时长的排最后 */
    fun duration(r: Recipe): Double = r.durationMinutes ?: Double.POSITIVE_INFINITY

    /**
     * 筛选顺序：主料 → 地域 → 类型 → 搜索 → 库存态 → 当季；再按所选排序稳定排序。
     * 输入保持 id 升序，即「默认」顺序。
     */
    fun apply(
        recipes: List<Recipe>,
        query: RecipeQuery,
        matches: Map<Long, MatchResult>,
        nutrition: Map<Long, DishNutrition>,
        pantryOff: Boolean,
        month: Int,
    ): List<Recipe> {
        val q = query.text.trim().lowercase()
        val out = recipes.filter { r ->
            (query.main.isEmpty() || r.mainCategory == query.main) &&
                (query.region.isEmpty() || r.region == query.region) &&
                (query.type.isEmpty() || r.cuisine == query.type) &&
                (q.isEmpty() || matches(r, q)) &&
                (pantryOff || query.avail == null || matches[r.id]?.status == query.avail) &&
                (!query.seasonOnly || seasonMatch(r, month))
        }
        // sortedWith 是稳定排序，与 sort.SliceStable 一致
        return when (query.sort) {
            RecipeSort.Default -> out
            RecipeSort.Fastest -> out.sortedWith(compareBy { duration(it) })
            RecipeSort.Newest -> out.sortedWith(compareByDescending { it.id })
            RecipeSort.Kcal -> out.sortedWith(compareBy { nutrition[it.id]?.nutrients?.kcal ?: 0.0 })
        }
    }

    /** 筛选面板的候选值，按出现次数降序，同次数按首次出现 */
    fun facet(recipes: List<Recipe>, pick: (Recipe) -> String): List<String> {
        val counts = LinkedHashMap<String, Int>()
        for (r in recipes) {
            val v = pick(r)
            if (v.isNotEmpty()) counts[v] = (counts[v] ?: 0) + 1
        }
        return counts.entries.sortedByDescending { it.value }.map { it.key }
    }
}
