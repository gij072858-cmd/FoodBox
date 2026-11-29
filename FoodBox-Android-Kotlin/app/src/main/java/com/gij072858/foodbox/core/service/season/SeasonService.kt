package com.gij072858.foodbox.core.service.season

import java.time.LocalDate

// 对照 FoodBox-Go internal/services/season/season.go；纯逻辑，月份由调用方传入

object SeasonService {

    /** 本地日历月份，1–12 */
    fun currentMonth(now: LocalDate = LocalDate.now()): Int = now.monthValue

    /** 空表或满 12 个月视为全年当季；1–12 以外的月份忽略 */
    fun inSeason(months: List<Int>, m: Int): Boolean {
        val window = normalize(months)
        if (window.isEmpty() || window.size == 12) return true
        return m in window
    }

    /** 真正的时令窗口：至少一个月且不是全年。「当季」筛选 = marked && inSeason */
    fun marked(months: List<Int>): Boolean {
        val window = normalize(months)
        return window.isNotEmpty() && window.size < 12
    }

    /** 如 "春 · 3–5 月"、"冬 · 12–2 月"，全年为 "全年" */
    fun label(months: List<Int>): String {
        val window = normalize(months)
        if (window.isEmpty() || window.size == 12) return "全年"
        return runs(window).joinToString("、") { runLabel(it) }
    }

    fun seasonName(m: Int): String = when (m) {
        3, 4, 5 -> "春"
        6, 7, 8 -> "夏"
        9, 10, 11 -> "秋"
        12, 1, 2 -> "冬"
        else -> ""
    }

    /** 丢掉越界与重复，升序 */
    internal fun normalize(months: List<Int>): List<Int> {
        val seen = BooleanArray(13)
        val out = ArrayList<Int>(months.size)
        for (m in months) {
            if (m < 1 || m > 12 || seen[m]) continue
            seen[m] = true
            out += m
        }
        out.sort()
        return out
    }

    /** 连续月份段，可跨年（start > end） */
    internal data class MonthRun(val start: Int, val end: Int)

    /** 同季连续的月份成一段，12 与 1 相连 */
    internal fun runs(window: List<Int>): List<MonthRun> {
        if (window.isEmpty()) return emptyList()
        val present = BooleanArray(13)
        for (m in window) present[m] = true
        fun starts(m: Int): Boolean {
            val prev = prevMonth(m)
            return !present[prev] || seasonName(prev) != seasonName(m)
        }
        val out = ArrayList<MonthRun>(4)
        for (m in window) {
            if (!starts(m)) continue
            var end = m
            var next = nextMonth(end)
            while (present[next] && next != m && seasonName(next) == seasonName(end)) {
                end = next
                next = nextMonth(next)
            }
            out += MonthRun(m, end)
        }
        return out
    }

    private fun prevMonth(m: Int): Int = if (m == 1) 12 else m - 1

    private fun nextMonth(m: Int): Int = if (m == 12) 1 else m + 1

    private fun runLabel(run: MonthRun): String {
        val same = oneSeason(run) ?: return monthRange(run)
        return "$same · " + monthRange(run)
    }

    private fun oneSeason(run: MonthRun): String? {
        val name = seasonName(run.start)
        var m = run.start
        while (true) {
            if (seasonName(m) != name) return null
            if (m == run.end) return name
            m = nextMonth(m)
        }
    }

    private fun monthRange(run: MonthRun): String =
        if (run.start == run.end) "${run.start} 月" else "${run.start}–${run.end} 月"
}
