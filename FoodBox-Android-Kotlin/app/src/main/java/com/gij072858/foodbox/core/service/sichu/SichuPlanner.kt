package com.gij072858.foodbox.core.service.sichu

import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.nutrition.NutritionCatalog
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.time.*
import kotlin.math.roundToInt

@Serializable data class DishDraft(val name: String = "", val cuisine: String = "", val mainCategory: String = "",
    val durationMinutes: Int = 0, val ingredients: List<Ingredient> = emptyList(), val steps: List<DraftStep> = emptyList())
@Serializable data class DraftStep(val instruction: String = "", val durationMinutes: Double = 0.0, val resources: List<String> = emptyList())
@Serializable data class PlanDish(val recipeId: Long = 0, val name: String = "", val brief: String = "", val durationMinutes: Int = 0,
    val waitMinutes: Int = 0, val kcal: Int = 0, val proteinG: Int = 0, val slot: String = "", val versionGroup: String = "",
    val serveNote: String = "", val draft: DishDraft? = null)
@Serializable data class PlanMeal(val title: String = "", val mealStyle: String = "", val dishes: List<PlanDish> = emptyList())
@Serializable data class MealPlan(val meals: List<PlanMeal> = emptyList(), val note: String = "") {
    val dishes get() = meals.flatMap { it.dishes }
}
data class DishCounts(val mains: Int = 1, val vegs: Int = 1, val soups: Int = 1) { val total get() = mains + vegs + soups }
data class PlanInput(val recipes: List<Recipe>, val stock: Set<String>? = null, val favorites: Set<Long> = emptySet(),
    val cooked: Map<Long, Int> = emptyMap(), val lastCooked: Map<Long, Long> = emptyMap(),
    val excludeIds: Set<Long> = emptySet(), val excludeGroups: Set<String> = emptySet(),
    val now: Instant = Instant.now(), val style: String = "combo", val meals: List<String> = listOf("午餐", "晚餐"),
    val servings: Int = 2, val counts: DishCounts = DishCounts(), val maxMinutes: Int = 0,
    val profile: SichuProfile = SichuProfile(), val questionnaire: UserProfile = UserProfile(),
    val diners: List<MemberProfile> = emptyList(), val catalog: NutritionCatalog? = null, val exploreRatio: Double = -1.0)

class MealConstraints(p: SichuProfile, q: UserProfile, diners: List<MemberProfile>) {
    private val v = SichuVocabulary
    private val restrictions = v.names(v.RestrictionOptions, p.restrictions.ifBlank { q.restrictions })
    val health = (v.names(v.HealthTagOptions, p.healthTags) + diners.flatMap { v.names(v.HealthTagOptions, it.healthTags) }).distinct()
    val allergens = (v.names(v.AllergenOptions, p.allergens) + diners.flatMap { v.names(v.AllergenOptions, it.allergens) }).distinct()
    private val notes = v.list(p.allergyNote.ifBlank { q.allergyNote })
    private val stages: Map<String, String> = buildMap {
        (listOf(p.healthStages) + diners.map { it.healthStages }).forEach { raw ->
            runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()?.forEach { (key, value) ->
                val tag = v.name(v.HealthTagOptions, key)
                if (v.HealthTagOptions.any { it.first == tag } && tag !in this) put(tag, value.jsonPrimitive.content)
            }
        }
    }
    val spicy = v.name(v.SpicyOptions, q.spicy)
    val salt = v.name(v.SaltOptions, q.saltiness)
    val goals = v.list(p.nutritionGoals.ifBlank { p.nutritionGoal }).map { v.name(v.GoalOptions, it) }
    fun violation(name: String, ingredients: List<String>): String? {
        val names = listOf(name) + ingredients
        fun hits(words: List<String>) = words.any { word -> names.any { it.contains(word, ignoreCase = true) } }
        if ("halal" in restrictions && hits(v.porkKeywords + v.alcoholKeywords)) return "与清真忌口冲突"
        if ("vegetarian" in restrictions && hits(v.meatKeywords)) return "与吃斋忌口冲突"
        allergens.forEach { if (hits(v.allergenKeywords[it].orEmpty())) return "含${v.label(v.AllergenOptions, it)}类过敏原" }
        if (hits(notes)) return "含过敏食材"
        health.forEach { if (hits(v.healthKeywords[it].orEmpty() + v.healthStageKeywords[stages[it]].orEmpty())) return "与${v.label(v.HealthTagOptions, it)}限制冲突" }
        return null
    }
}

/** Port of plan.go, taxonomy.go and validate.go; application pool policies are applied before this engine. */
object SichuPlanner {
    private val protein = setOf("猪肉", "牛肉", "羊肉", "鸡肉", "鸭肉", "鱼类", "虾蟹贝", "其他海鲜", "蛋类", "豆制品")
    private val vegetables = setOf("蔬菜", "菌菇")
    private val bowls = listOf("盖饭", "拌饭", "焖饭", "煲仔饭", "手抓饭", "焗饭", "炒饭", "炒面", "炒粉", "拌面", "拌粉", "烩面", "焖面", "汤面", "拉面", "刀削面", "乌冬", "意面", "米线", "米粉", "河粉", "粥", "饭包", "肉饼", "糊塌子", "一锅出")
    fun group(name: String) = name.trim().replace(Regex("（[^（）]*）\\s*$"), "").trim().ifBlank { name.trim() }
    fun group(r: Recipe) = r.versionGroup.trim().ifBlank { group(r.name) }
    fun slot(r: Recipe): String = when { r.cuisine.trim() == "汤羹" -> "soup"; bowls.any { it in r.name } -> "core"; r.mainCategory in vegetables -> "veg"; else -> "main" }
    private fun fits(r: Recipe, slot: String) = when (slot) {
        "soup" -> r.cuisine.trim() == "汤羹"
        "core" -> bowls.any { it in r.name } && r.cuisine.trim() != "汤羹"
        "veg" -> r.mainCategory.trim() in vegetables && r.cuisine.trim() != "汤羹"
        "main" -> r.mainCategory.trim() in protein && r.cuisine.trim() != "汤羹"
        else -> false
    }
    private fun spicy(s: String) = when {
        listOf("重辣", "特辣", "爆辣", "变态辣").any { it in s } -> 3
        listOf("麻辣", "香辣", "辣椒", "剁椒", "泡椒", "小米辣", "花椒", "芥末").any { it in s } -> 2
        listOf("辣", "麻").any { it in s } -> 1
        else -> 0
    }
    fun score(r: Recipe, input: PlanInput): Int = score(r, input, MealConstraints(input.profile, input.questionnaire, input.diners))
    private fun score(r: Recipe, input: PlanInput, prefs: MealConstraints): Int {
        var s = if (r.seasonMonths.isEmpty() || input.now.atZone(ZoneId.systemDefault()).monthValue in r.seasonMonths) 4 else 0
        s += r.ingredients.count { it.required && it.name.trim().lowercase() in input.stock.orEmpty() }.coerceAtMost(3) * 3
        if (r.id in input.favorites) s += 3
        val cooked = input.cooked[r.id] ?: 0
        if (cooked > 0) s += if (cooked > 3) 0 else 2
        input.lastCooked[r.id]?.let { if (input.now.epochSecond - it < 7 * 86400) s -= 6 }
        val heat = spicy(r.name)
        s += when (prefs.spicy) { "none" -> if (heat > 0) -8 else 0; "mild" -> if (heat >= 2) -4 else if (heat == 1) 2 else 0; "medium" -> if (heat in 1..2) 2 else 0; "hot" -> if (heat > 0) 4 else 0; else -> 0 }
        if (listOf("咸", "酱", "腊", "腌", "卤", "豆豉", "腐乳", "咸菜", "榨菜").any { it in r.name }) s += when (prefs.salt) { "light" -> -4; "heavy" -> 2; else -> 0 }
        if (prefs.goals.any { it in listOf("fatLoss", "sugarControl") }) {
            if (listOf("蒸", "焯", "凉拌", "白灼", "清炒").any { it in r.name }) s += 3
            if (listOf("炸", "酥", "红烧", "糖醋", "拔丝", "油焖").any { it in r.name }) s -= 3
        }
        if ("muscleGain" in prefs.goals && r.mainCategory in protein) s += 2
        if ("lowPurine" in prefs.goals && listOf("内脏", "浓汤", "虾", "蟹", "贝").any { it in r.name }) s -= 4
        val duration = (r.durationMinutes ?: 0.0).roundToInt()
        if (duration > 60) s -= (duration - 60) / 20
        return s
    }
    fun legalRecipes(input: PlanInput): List<Recipe> {
        val prefs = MealConstraints(input.profile, input.questionnaire, input.diners)
        return input.recipes.filter { r -> r.id != 0L && r.isDish && r.id !in input.excludeIds && group(r) !in input.excludeGroups &&
            prefs.violation(r.name, r.ingredients.map { it.name }) == null && (input.maxMinutes <= 0 || (r.durationMinutes ?: 0.0).roundToInt() <= input.maxMinutes) }
            .map { it to score(it,input,prefs) }.sortedWith(compareByDescending<Pair<Recipe,Int>> { it.second }.thenBy { it.first.id }).map { it.first }
    }
    private fun dish(r: Recipe, slot: String, input: PlanInput): PlanDish {
        val n = input.catalog?.recipe(r)
        val duration = (r.durationMinutes ?: 0.0).roundToInt()
        val reasons = buildList {
            if(r.ingredients.count { it.required && it.name.trim().lowercase() in input.stock.orEmpty() } >= 2) add("食材在库")
            if(r.seasonMonths.isNotEmpty() && r.seasonMonths.size < 12 && input.now.atZone(ZoneId.systemDefault()).monthValue in r.seasonMonths) add("当季")
            if(r.id in input.favorites) add("你收藏过") else if((input.cooked[r.id] ?: 0) > 0) add("你做过")
        }
        val brief = reasons.joinToString("，").ifBlank { if(duration in 1..25) "二十来分钟能上桌" else "家常稳妥" }
        return PlanDish(r.id, r.name, brief = brief, durationMinutes = duration,
            kcal = n?.kcal?.roundToInt() ?: 0, proteinG = n?.proteinG?.roundToInt() ?: 0, slot = slot, versionGroup = group(r))
    }
    fun plan(input: PlanInput, locked: Map<Pair<Int, Int>, PlanDish> = emptyMap()): MealPlan {
        require(input.meals.isNotEmpty()) { "请至少选择一个餐段" }
        val counts = input.counts
        require(counts.mains >= 0 && counts.vegs >= 0 && counts.soups >= 0) { "菜数不能为负" }
        val slots = when (input.style) { "oneBowl" -> listOf("core", "soup"); "custom" -> List(counts.mains) { "main" } + List(counts.vegs) { "veg" } + List(counts.soups) { "soup" }; else -> listOf("main", "veg", "soup") }
        require(slots.isNotEmpty()) { "自由配餐至少要选一道菜" }
        val pool = legalRecipes(input)
        val usedIds = locked.values.map { it.recipeId }.toMutableSet()
        val usedGroups = locked.values.map { it.versionGroup.ifBlank { group(it.name) } }.toMutableSet()
        val usedNames = locked.values.map { group(it.name) }.toMutableSet()
        val ratio = (if (input.exploreRatio < 0) input.profile.exploreRatio else input.exploreRatio).let { if (it in 0.0..1.0) it else 0.3 }
        val exploreCount = (input.meals.size * slots.size * ratio).roundToInt()
        var index = 0
        val meals = input.meals.mapIndexed { mi, title ->
            val dishes = slots.mapIndexedNotNull { di, slot ->
                val explore = index++ < exploreCount
                locked[mi to di]?.let { return@mapIndexedNotNull it }
                val candidates = pool.filter { fits(it, slot) && it.id !in usedIds && group(it) !in usedGroups && group(it.name) !in usedNames }
                val rec = candidates.firstOrNull { (it.id in input.favorites || (input.cooked[it.id] ?: 0) > 0) != explore } ?: candidates.firstOrNull()
                if (rec == null && input.style == "oneBowl" && slot == "soup") return@mapIndexedNotNull null
                requireNotNull(rec) { "没有更多合规的${slotLabel(slot)}，请调整库存或菜数" }
                usedIds += rec.id; usedGroups += group(rec); usedNames += group(rec.name)
                dish(rec, slot, input)
            }
            PlanMeal(title, input.style, dishes)
        }
        return MealPlan(meals,localNote(meals,exploreCount > 0)).also { validate(it, input) }
    }
    private fun localNote(meals: List<PlanMeal>, explored: Boolean) =
        "本地策略：${meals.size} 餐 ${meals.sumOf { it.dishes.size }} 道，热量与蛋白是估算。" + if(explored) " 按探索比例留了新鲜位。" else ""
    fun enrich(plan: MealPlan, input: PlanInput): MealPlan {
        val recipes = input.recipes.associateBy { it.id }
        return plan.copy(meals = plan.meals.map { meal -> meal.copy(mealStyle = meal.mealStyle.ifBlank { input.style }, dishes = meal.dishes.map { d ->
            val r = recipes[d.recipeId]
            if (r != null) {
                val local = dish(r, d.slot.ifBlank { slot(r) }, input)
                d.copy(name = d.name.ifBlank { r.name }, durationMinutes = if (d.durationMinutes == 0) local.durationMinutes else d.durationMinutes,
                    kcal = if (d.kcal == 0 && d.proteinG == 0) local.kcal else d.kcal,
                    proteinG = if (d.kcal == 0 && d.proteinG == 0) local.proteinG else d.proteinG, slot = local.slot, versionGroup = local.versionGroup)
            } else d.copy(name = d.name.ifBlank { d.draft?.name.orEmpty() }, versionGroup = group(d.name), durationMinutes = if (d.durationMinutes == 0) d.draft?.durationMinutes ?: 0 else d.durationMinutes)
        }) })
    }
    fun validate(plan: MealPlan, input: PlanInput) {
        require(plan.meals.isNotEmpty()) { "配餐结果为空" }
        require(plan.meals.map { it.title } == input.meals) { "配餐餐段不匹配" }
        val recipes = input.recipes.associateBy { it.id }
        val prefs = MealConstraints(input.profile, input.questionnaire, input.diners)
        val ids = mutableSetOf<Long>(); val groups = mutableSetOf<String>()
        plan.meals.forEach { meal ->
            val shapes = meal.dishes.map { d ->
                val r = if (d.recipeId != 0L) requireNotNull(recipes[d.recipeId]) { "菜式不在库里" } else d.draft?.let { Recipe(id = 0, name = d.name.ifBlank { it.name }, mainCategory = it.mainCategory, cuisine = it.cuisine, ingredients = it.ingredients) }
                requireNotNull(r) { "新菜缺少做法" }
                require(d.name.isNotBlank() && r.isDish) { "菜式名称或类型无效" }
                require(groups.add(d.versionGroup.ifBlank { group(d.name) })) { "菜式重复" }
                if (d.recipeId != 0L) require(ids.add(d.recipeId) && d.recipeId !in input.excludeIds && group(r) !in input.excludeGroups) { "菜式重复或已排除" }
                require(prefs.violation(r.name, r.ingredients.map { it.name }) == null) { prefs.violation(r.name, r.ingredients.map { it.name }).orEmpty() }
                require(input.maxMinutes <= 0 || (r.durationMinutes ?: 0.0).toInt() <= input.maxMinutes) { "超过时长上限" }
                d.draft?.let { require(it.ingredients.isNotEmpty() && it.steps.isNotEmpty() && it.steps.all { st -> st.instruction.isNotBlank() } && it.durationMinutes >= 0) { "新菜做法不完整" } }
                r
            }
            if (input.style == "oneBowl") require(shapes.size in 1..2 && fits(shapes.first(), "core") && (shapes.size == 1 || fits(shapes[1], "soup"))) { "一碗端结构不合规" }
            else {
                val counts = if (input.style == "custom") input.counts else DishCounts()
                require(shapes.size == counts.total && shapes.count { fits(it, "main") } == counts.mains && shapes.count { fits(it, "veg") } == counts.vegs && shapes.count { fits(it, "soup") } == counts.soups) { "荤素汤数量不匹配" }
            }
        }
    }
    fun replace(input: PlanInput, plan: MealPlan, mi: Int, di: Int): MealPlan {
        val old = plan.meals[mi].dishes[di]
        val ids = plan.dishes.map { it.recipeId }.toSet()
        val groups = plan.dishes.map { it.versionGroup.ifBlank { group(it.name) } }.toSet()
        val slot = old.slot.ifBlank { input.recipes.firstOrNull { it.id == old.recipeId }?.let { slot(it) } ?: "main" }
        val candidates = legalRecipes(input).filter { fits(it, slot) && it.id !in ids && group(it) !in groups }
        val next = candidates.firstOrNull { it.id in input.favorites || (input.cooked[it.id] ?: 0) > 0 } ?: candidates.firstOrNull()
        requireNotNull(next) { "没有更多合规的替换菜" }
        val meals = plan.meals.mapIndexed { i, m -> if (i != mi) m else m.copy(dishes = m.dishes.mapIndexed { j, d -> if (j == di) dish(next, slot, input) else d }) }
        return plan.copy(meals = meals,note = localNote(meals,false)).also { validate(it, input) }
    }
    fun slotLabel(slot: String) = when(slot) { "main" -> "主菜"; "veg" -> "蔬菜类菜"; "soup" -> "汤"; "core" -> "一碗端"; else -> "配菜" }
}
