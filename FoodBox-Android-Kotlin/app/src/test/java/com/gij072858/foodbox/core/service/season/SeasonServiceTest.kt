package com.gij072858.foodbox.core.service.season

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

// 用例照搬 FoodBox-Go internal/services/season/season_test.go
class SeasonServiceTest {

    private val all = (1..12).toList()

    @Test
    fun currentMonth() {
        assertEquals(11, SeasonService.currentMonth(LocalDate.of(2026, 11, 5)))
        assertEquals(1, SeasonService.currentMonth(LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun inSeason() {
        data class Case(val name: String, val months: List<Int>, val month: Int, val want: Boolean)
        val cases = listOf(
            Case("empty is all year", emptyList(), 7, true),
            Case("twelve months is all year", all, 2, true),
            Case("inside spring", listOf(3, 4, 5), 4, true),
            Case("before spring", listOf(3, 4, 5), 2, false),
            Case("after spring", listOf(3, 4, 5), 6, false),
            Case("winter crosses the year", listOf(12, 1, 2), 1, true),
            Case("winter crosses the year backwards", listOf(12, 1, 2), 12, true),
            Case("winter ends with february", listOf(12, 1, 2), 3, false),
            Case("unsorted input", listOf(9, 10, 11), 10, true),
            Case("out of range ignored", listOf(0, 13, 4), 4, true),
            Case("out of range alone", listOf(0, 13), 4, true),
        )
        for (c in cases) assertEquals(c.name, c.want, SeasonService.inSeason(c.months, c.month))
    }

    @Test
    fun marked() {
        assertFalse(SeasonService.marked(emptyList()))
        assertFalse(SeasonService.marked(all))
        assertTrue(SeasonService.marked(listOf(3, 4, 5)))
        assertTrue(SeasonService.marked(listOf(12, 1, 2)))
    }

    @Test
    fun label() {
        val cases = listOf(
            emptyList<Int>() to "全年",
            all to "全年",
            listOf(3, 4, 5) to "春 · 3–5 月",
            listOf(3) to "春 · 3 月",
            listOf(6, 7, 8) to "夏 · 6–8 月",
            listOf(9, 10, 11) to "秋 · 9–11 月",
            listOf(12, 1, 2) to "冬 · 12–2 月",
            listOf(12, 1) to "冬 · 12–1 月",
            listOf(1, 2) to "冬 · 1–2 月",
            listOf(3, 4, 5, 6, 7, 8) to "春 · 3–5 月、夏 · 6–8 月",
            listOf(6, 7, 8, 9, 10, 11) to "夏 · 6–8 月、秋 · 9–11 月",
            listOf(11, 12, 1, 2, 3) to "春 · 3 月、秋 · 11 月、冬 · 12–2 月",
        )
        for ((months, want) in cases) assertEquals(months.toString(), want, SeasonService.label(months))
    }

    @Test
    fun labelBytesMatchGoSource() {
        // 源文件中点为 U+00B7（C2 B7），区间为 en dash U+2013（E2 80 93）
        val s = SeasonService.label(listOf(3, 4, 5))
        assertTrue(s.contains('·'))
        assertTrue(s.contains('–'))
    }

    @Test
    fun labelWinterCrossingYear() {
        assertEquals("冬 · 12–1 月", SeasonService.label(listOf(1, 12)))
        assertEquals("冬 · 12–2 月", SeasonService.label(listOf(2, 12, 1)))
    }

    @Test
    fun seasonName() {
        val want = mapOf(
            1 to "冬", 2 to "冬", 3 to "春", 4 to "春", 5 to "春", 6 to "夏",
            7 to "夏", 8 to "夏", 9 to "秋", 10 to "秋", 11 to "秋", 12 to "冬",
            0 to "", 13 to "",
        )
        for ((m, name) in want) assertEquals("month $m", name, SeasonService.seasonName(m))
    }
}
