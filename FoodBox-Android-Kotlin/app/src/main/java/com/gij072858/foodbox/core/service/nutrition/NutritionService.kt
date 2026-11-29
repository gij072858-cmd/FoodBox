package com.gij072858.foodbox.core.service.nutrition

import com.gij072858.foodbox.core.domain.*
import java.time.*
import kotlin.math.roundToInt

/** Port of services/nutrition/energy.go and aggregator.go. All quantities are estimates per serving. */
data class Energy(val bmr: Int = 0, val tdee: Int = 0, val targetKcal: Int = 0,
    val proteinG: Int = 0, val fatG: Int = 0, val carbG: Int = 0)
data class DayIntake(val date: LocalDate, val nutrients: Nutrients = Nutrients(), val dishes: Int = 0,
    val full: Int = 0, val partial: Int = 0, val uncovered: Int = 0, val purineMissing: Int = 0) {
    val estimate get() = nutrients.takeIf { full + partial > 0 }
    val purineEstimate get() = estimate?.purineMg?.takeIf { purineMissing < dishes }
}
data class IntakeReport(val days: List<DayIntake>, val focus: LocalDate?, val purine: PurineLevel,
    val topKcal: List<Contribution>, val topProtein: List<Contribution>, val topPurine: List<Contribution>) {
    val today get() = days.last()
}
object NutritionService {
    fun energy(p: SichuProfile): Energy {
        if (p.heightCm <= 0 || p.weightKg <= 0 || p.age <= 0) return Energy()
        val sex = p.sex.lowercase().trim()
        val adjust = when { sex in listOf("male", "m") || "男" in sex -> 5.0; sex in listOf("female", "f") || "女" in sex -> -161.0; else -> -78.0 }
        val activity = p.activityLevel.lowercase()
        val factor = when {
            has(activity, "sedentary", "久坐", "少动", "轻体力") -> 1.2
            has(activity, "veryactive", "极高", "高强度训练") -> 1.9
            has(activity, "light", "轻度") -> 1.375
            has(activity, "moderate", "中度") -> 1.55
            has(activity, "active", "高强度") -> 1.725
            else -> 1.2
        }
        val stage = p.lifeStage.lowercase()
        val extra = when {
            has(stage, "preparing", "备孕") -> 0
            has(stage, "lactat", "哺乳", "月子") -> 500
            has(stage, "pregnan", "孕") -> 300
            has(stage, "postsurgery", "postpartum", "术后", "恢复") -> 200
            else -> 0
        }
        val goals = (p.nutritionGoals.ifBlank { p.nutritionGoal }).lowercase()
        val spec = when {
            has(goals, "减脂", "fatloss", "fat", "cut") -> Triple(-0.15, 1.6, 0.25)
            has(goals, "增肌", "muscle", "bulk") -> Triple(0.10, 1.8, 0.30)
            else -> Triple(0.0, 1.2, 0.275)
        }
        val bmr = 10 * p.weightKg + 6.25 * p.heightCm - 5 * p.age + adjust
        val tdee = bmr * factor + extra
        val target = if (p.calorieTarget > 0) p.calorieTarget else (tdee * (1 + spec.first)).coerceAtLeast(1200.0).roundToInt()
        val protein = (p.weightKg * spec.second).roundToInt()
        val fat = (target * spec.third / 9).roundToInt()
        return Energy(bmr.roundToInt(), tdee.roundToInt(), target, protein, fat,
            ((target - protein * 4 - fat * 9).coerceAtLeast(0) / 4.0).roundToInt())
    }

    fun analyze(records: List<Record>, recipes: Map<Long, Recipe>, catalog: NutritionCatalog,
        now: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): IntakeReport {
        val buckets = (6 downTo 0).map { DayIntake(now.minusDays(it.toLong())) }.toMutableList()
        val parts = mutableMapOf<Long, List<Contribution>>()
        fun partsOf(r: Recipe) = parts.getOrPut(r.id) { catalog.breakdown(r) }
        fun date(r: Record) = Instant.ofEpochSecond(r.completedAt).atZone(zone).toLocalDate()
        records.forEach { record ->
            val i = buckets.indexOfFirst { it.date == date(record) }
            if (i < 0) return@forEach
            val old = buckets[i]
            val recipe = recipes[record.recipeId]
            if (recipe == null) buckets[i] = old.copy(dishes = old.dishes + 1, uncovered = old.uncovered + 1,
                purineMissing = old.purineMissing + 1)
            else {
                val breakdown = partsOf(recipe)
                val n = NutritionCatalog.sumContributions(breakdown)
                buckets[i] = old.copy(nutrients = old.nutrients + n, dishes = old.dishes + 1,
                    full = old.full + if (n.coverage == Coverage.FULL) 1 else 0,
                    partial = old.partial + if (n.coverage == Coverage.PARTIAL) 1 else 0,
                    uncovered = old.uncovered + if (n.coverage == Coverage.NONE) 1 else 0,
                    purineMissing = old.purineMissing + if (breakdown.any { it.matched && it.purineKnown }) 0 else 1)
            }
        }
        val focus = buckets.lastOrNull { it.dishes > 0 }?.date
        val focusRecipes = records.filter { date(it) == focus }.mapNotNull { recipes[it.recipeId] }
        val allParts = focusRecipes.flatMap { partsOf(it) }.filter { it.matched && it.grams > 0 }
        val contributions = allParts.groupBy { catalog.canonical(it.name) }.map { (name, rows) ->
            Contribution(name, grams = rows.sumOf { it.servedGrams }, servedGrams = rows.sumOf { it.servedGrams }, matched = true,
                kcal = rows.sumOf { it.kcal }, proteinG = rows.sumOf { it.proteinG }, purineMg = rows.sumOf { it.purineMg })
        }
        fun top(metric: (Contribution) -> Double) = contributions.filter { metric(it) > 0 }
            .sortedWith(compareByDescending(metric).thenBy { it.name }).take(6)
        val purine = focusRecipes.map { catalog.dishLevel(it.ingredients.map { ing -> ing.name }) }.maxByOrNull { it.severity } ?: PurineLevel.Unknown
        return IntakeReport(buckets, focus, purine, top { it.kcal }, top { it.proteinG }, top { it.purineMg })
    }
    private fun has(s: String, vararg words: String) = words.any { it in s }
}
