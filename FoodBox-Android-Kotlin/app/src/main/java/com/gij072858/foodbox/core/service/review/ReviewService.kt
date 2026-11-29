package com.gij072858.foodbox.core.service.review

import com.gij072858.foodbox.core.domain.Record
import com.gij072858.foodbox.core.domain.Recipe
import java.time.*

data class RankedDish(val id: Long, val name: String, val count: Int)
data class YearReview(val year: Int, val dishes: Int, val days: Int, val longestStreak: Int,
    val months: List<Int>, val top: List<RankedDish>, val cuisines: List<Pair<String, Int>>)
/** Pure port of services/review/review.go. Calendar operations deliberately use LocalDate. */
object ReviewService {
    fun date(record: Record, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochSecond(record.completedAt).atZone(zone).toLocalDate()
    fun countByDay(records: List<Record>, zone: ZoneId = ZoneId.systemDefault()) = records.groupingBy { date(it, zone) }.eachCount()
    fun streak(records: List<Record>, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Int {
        val days = countByDay(records, zone)
        var cursor = if (today in days) today else today.minusDays(1)
        var n = 0
        while (cursor in days) { n++; cursor = cursor.minusDays(1) }
        return n
    }
    fun years(records: List<Record>, zone: ZoneId = ZoneId.systemDefault()) = records.map { date(it, zone).year }.distinct().sortedDescending()
    fun build(records: List<Record>, recipes: Map<Long, Recipe>, year: Int, zone: ZoneId = ZoneId.systemDefault()): YearReview {
        val rows = records.filter { date(it, zone).year == year }
        val days = rows.map { date(it, zone) }.distinct().sorted()
        var longest = 0; var run = 0; var previous: LocalDate? = null
        days.forEach { d -> run = if (previous?.plusDays(1) == d) run + 1 else 1; longest = maxOf(longest, run); previous = d }
        val counts = rows.groupingBy { it.recipeId }.eachCount()
        val top = counts.map { (id, n) -> RankedDish(id, recipes[id]?.name ?: "已删除的菜式", n) }
            .sortedWith(compareByDescending<RankedDish> { it.count }.thenBy { it.name }.thenBy { it.id }).take(5)
        val cuisines = counts.entries.groupBy { (id, _) -> recipes[id]?.let { it.cuisine.ifBlank { it.region }.ifBlank { it.mainCategory } }?.ifBlank { "未分类" } ?: "未分类" }
            .map { (label, entries) -> label to entries.sumOf { it.value } }.sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        return YearReview(year, rows.size, days.size, longest, (1..12).map { m -> rows.count { date(it, zone).monthValue == m } }, top, cuisines)
    }
}
