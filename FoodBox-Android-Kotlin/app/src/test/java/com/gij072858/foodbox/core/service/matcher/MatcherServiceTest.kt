package com.gij072858.foodbox.core.service.matcher

import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.testing.FileAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 用例照搬 FoodBox-Go internal/services/matcher/matcher_test.go
class MatcherServiceTest {

    private val m = MatcherService.load(FileAssetSource)

    private fun ing(name: String, required: Boolean) = Ingredient(name = name, required = required, amount = 1.0)

    private fun item(name: String, depleted: Boolean) = Item(name = name, isDepleted = depleted)

    private fun recipe(id: Long, vararg ingredients: Ingredient) =
        Recipe(id = id, name = "测试菜", ingredients = ingredients.toList())

    @Test
    fun aliasAndThreeStates() {
        // 与桌面端的差异：桌面端 v1 合同把已用完的鸡蛋算在库，结果为 CanCook；
        // 移动端用完即缺，所以这里是 Almost、缺 1 样。西红柿仍经别名匹配 番茄。
        var r = recipe(1, ing("番茄", true), ing("鸡蛋", true), ing("盐", true))
        var res = m.match(r, listOf(item("西红柿", false), item("鸡蛋", true), item("盐", false)))
        assertEquals(MatchStatus.Almost, res.status)
        assertEquals(listOf("鸡蛋"), res.missing.map { it.name })

        // 缺 1–2 样必需食材为 almost
        r = recipe(2, ing("猪肉", true), ing("青椒", true), ing("蒜", true), ing("酱油", false))
        res = m.match(r, listOf(item("猪肉", false)))
        assertEquals(MatchStatus.Almost, res.status)
        assertEquals(2, res.missing.size)
        assertEquals("缺：青椒、蒜", res.missingLabel)

        // 缺 3 样为 far；可选食材不影响状态
        r = recipe(3, ing("牛肉", true), ing("土豆", true), ing("胡萝卜", true), ing("香菜", false))
        res = m.match(r, emptyList())
        assertEquals(MatchStatus.FarAway, res.status)
        assertEquals(3, res.missing.size)

        // 只有可选食材时不决定状态
        r = recipe(4, ing("鸡蛋", false))
        assertEquals(MatchStatus.CanCook, m.match(r, emptyList()).status)
    }

    @Test
    fun matchAllBuildsStockOnce() {
        val recipes = (1..200).map { recipe(it.toLong(), ing("食材A", true), ing("食材B", true)) }
        val items = List(200) { item("食材A", false) }
        val results = m.matchAll(recipes, items)
        assertEquals(recipes.size, results.size)
        for (res in results.values) {
            assertEquals(MatchStatus.Almost, res.status)
            assertEquals(1, res.missing.size)
        }
    }

    @Test
    fun depletedRowStaysMissingButRestoredRowCounts() {
        val r = recipe(5, ing("鸡蛋", true))
        assertEquals(MatchStatus.Almost, m.match(r, listOf(item("鸡蛋", true))).status)
        assertEquals(MatchStatus.CanCook, m.match(r, listOf(item("鸡蛋", false))).status)
    }

    @Test
    fun missingAndOptionalShareOneDedupSet() {
        // 同一规范名在必需里记过一次，可选里不再重复
        val r = recipe(6, ing("番茄", true), ing("西红柿", false), ing("番茄", true))
        val res = m.match(r, emptyList())
        assertEquals(1, res.missing.size)
        assertTrue(res.optionalMissing.isEmpty())
    }

    @Test
    fun normalizeDropsGoWhitespaceAndLowercases() {
        assertEquals("abc番茄", MatcherService.normalize(" A b\tC\n番　茄 "))
        // Go unicode.IsSpace 认而 Java isWhitespace 不认的几个
        assertEquals("番茄", MatcherService.normalize("番 茄  "))
        // Java 认而 Go 不认的 U+001C 保留
        assertEquals("ab", MatcherService.normalize("ab"))
        assertEquals("ǆ", MatcherService.normalize("Ǆ"))
    }

    @Test
    fun canonicalUsesShippedAliasMap() {
        assertEquals(m.canonical("番茄"), m.canonical("西红柿"))
        assertEquals(m.canonical("番茄"), m.canonical(" 西 红 柿 "))
        assertEquals("表里没有的食材", m.canonical("表里没有的食材"))
    }
}
