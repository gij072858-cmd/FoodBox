package com.gij072858.foodbox.core.service.nutrition

import com.gij072858.foodbox.core.domain.Ingredient

// 对照 FoodBox-Go internal/services/nutrition/units.go；家用量具，不是实验室数据

object Units {

    /**
     * 用量 × 单位换算为可食部克数。不认识的单位返回 null，调用方回落典型份量并标为部分估算。
     * 只有数字没有单位按克算，与编辑器快速录入一致。
     */
    fun gramsFor(name: String, amount: Double, unit: String): Double? {
        if (amount <= 0) return null
        if (unit.trim().isEmpty()) return amount
        val u = canonicalUnit(unit) ?: return null
        return when (u) {
            "g" -> amount
            "kg" -> amount * 1000
            "jin" -> amount * 500
            "liang" -> amount * 50
            "ml" -> amount
            "l" -> amount * 1000
            "cw" -> amount * 200
            "cup" -> amount * 240
            "tsp" -> amount * 3
            "tbsp" -> amount * spoonGrams(name)
            "piece" -> amount * perPieceGrams(name)
            "root" -> amount * perRootGrams(name)
            "slice" -> amount * 15
            "chunk" -> amount * 30
            "strip" -> amount * 40
            "clove" -> amount * 5
            "head" -> amount * 40
            "floret" -> amount * 15
            "handful" -> amount * 100
            "grain" -> amount * maxOf(perPieceGrams(name) / 3, 2.0)
            "pellet" -> amount * 2
            "stretch" -> amount * 30
            "sheet" -> amount * 15
            "skewer" -> amount * 60
            "stick" -> amount * 30
            "pinch" -> amount * 2
            "drop" -> amount * 1
            else -> null
        }
    }

    private val unitAliases: Map<String, String> = mapOf(
        "" to "",
        "克" to "g", "公克" to "g", "g" to "g", "gram" to "g", "grams" to "g",
        "kg" to "kg", "千克" to "kg", "公斤" to "kg", "kilogram" to "kg",
        "斤" to "jin",
        "两" to "liang",
        "ml" to "ml", "毫升" to "ml", "cc" to "ml",
        "l" to "l", "升" to "l", "liter" to "l", "litre" to "l",
        "个" to "piece", "只" to "piece", "支" to "piece", "枚" to "piece",
        "根" to "root", "条" to "strip", "片" to "slice", "块" to "chunk",
        "瓣" to "clove", "头" to "head", "朵" to "floret",
        "颗" to "grain", "粒" to "pellet",
        "把" to "handful", "扎" to "handful", "棵" to "handful",
        "段" to "stretch", "张" to "sheet", "串" to "skewer",
        "勺" to "tbsp", "大勺" to "tbsp", "汤勺" to "tbsp", "汤匙" to "tbsp", "满勺" to "tbsp",
        "茶匙" to "tsp", "小勺" to "tsp", "茶勺" to "tsp",
        "碗" to "cw", "杯" to "cup",
        "撮" to "pinch", "滴" to "drop",
    )

    /** 罐 / 包 / 袋等容器单位不是重量，返回 null */
    internal fun canonicalUnit(unit: String): String? {
        val u = unit.trim().lowercase().replace(" ", "")
        return unitAliases[u]
    }

    /** 长名在前，避免 洋葱 被 葱 吃掉 */
    private val pieceOrder: List<Pair<String, Double>> = listOf(
        "娃娃菜" to 200.0, "大白菜" to 500.0, "小白菜" to 150.0,
        "西兰花" to 300.0, "胡萝卜" to 100.0, "白萝卜" to 300.0,
        "西红柿" to 150.0, "小米椒" to 5.0, "干辣椒" to 2.0,
        "杏鲍菇" to 60.0, "金针菇" to 50.0, "饺子皮" to 10.0, "馄饨皮" to 8.0,
        "鸡腿" to 120.0, "鸡翅" to 60.0, "番茄" to 150.0, "土豆" to 150.0,
        "洋葱" to 200.0, "青椒" to 60.0, "尖椒" to 30.0, "茄子" to 200.0,
        "黄瓜" to 150.0, "冬瓜" to 500.0, "南瓜" to 300.0, "玉米" to 200.0,
        "山药" to 200.0, "莲藕" to 200.0, "菜花" to 300.0, "生菜" to 150.0,
        "苹果" to 200.0, "香蕉" to 120.0, "柠檬" to 100.0, "香菇" to 20.0,
        "馒头" to 100.0, "包子" to 80.0, "面包" to 50.0, "豆腐" to 200.0,
        "鸡蛋" to 50.0, "鸭蛋" to 60.0, "皮蛋" to 60.0, "虾" to 12.0,
        "梨" to 200.0, "橙子" to 200.0,
    )

    internal fun perPieceGrams(name: String): Double =
        pieceOrder.firstOrNull { name.contains(it.first) }?.second ?: 120.0

    internal fun perRootGrams(name: String): Double = when {
        containsAny(name, "葱", "香菜", "韭菜", "蒜苗", "菠菜", "芹菜") -> 40.0
        containsAny(name, "胡萝卜", "黄瓜", "茄子", "西葫芦") -> 100.0
        containsAny(name, "山药", "白萝卜", "莲藕", "玉米") -> 180.0
        else -> 80.0
    }

    internal fun spoonGrams(name: String): Double = when {
        containsAny(name, "油", "香油", "麻油", "花椒油", "橄榄") -> 10.0
        containsAny(name, "酱", "豆瓣", "蚝油", "豆豉", "腐乳", "番茄沙司", "沙拉") -> 15.0
        containsAny(name, "糖", "盐", "淀粉", "味精", "鸡精", "胡椒", "花椒", "孜然", "五香", "十三香", "咖喱") -> 10.0
        containsAny(name, "生抽", "老抽", "酱油", "料酒", "醋", "黄酒", "味淋", "蜂蜜") -> 12.0
        else -> 12.0
    }

    /** 顺序即优先级：特例在前，通用在后 */
    private val typicalTable: List<Pair<List<String>, Double>> = listOf(
        listOf("牛油果") to 150.0,
        listOf("猪油渣") to 20.0,
        listOf("猪油", "鸡油", "鸭油", "牛油", "荤油") to 15.0,
        listOf("虾皮", "海米", "虾米") to 8.0,
        listOf("花生米") to 20.0,
        listOf("干香菇", "干木耳", "干蘑菇", "香菇干", "木耳干") to 10.0,
        listOf("小米辣", "小米椒", "朝天椒") to 5.0,
        listOf("洋葱") to 150.0,
        listOf("枸杞", "党参", "当归", "黄芪") to 10.0,
        listOf("紫苏", "九层塔", "香茅", "薄荷") to 10.0,

        listOf("食用油", "植物油", "花生油", "玉米油", "菜籽油", "橄榄油") to 15.0,
        listOf("香油", "麻油", "花椒油") to 5.0,
        listOf("盐") to 3.0,
        listOf("白糖", "冰糖", "砂糖", "红糖", "黑糖") to 8.0,
        listOf("生抽", "味极鲜") to 10.0,
        listOf("老抽") to 6.0,
        listOf("酱油", "鱼露", "蒸鱼豉油", "白灼汁") to 10.0,
        listOf("蚝油") to 10.0,
        listOf("料酒", "黄酒", "花雕", "米酒", "醪糟", "味淋", "清酒", "啤酒", "葡萄酒", "白酒") to 10.0,
        listOf("醋") to 8.0,
        listOf("味精", "鸡精", "鸡汁", "鸡粉", "牛肉粉") to 2.0,
        listOf("辣椒粉", "红椒粉", "泡打粉", "酵母", "咖喱粉", "奥尔良粉", "香菜籽粉", "五香粉", "十三香") to 3.0,
        listOf("淀粉", "生粉") to 8.0,
        listOf("豆瓣", "甜面酱", "黄豆酱", "老干妈", "辣椒酱") to 15.0,
        listOf("番茄酱", "番茄沙司") to 15.0,
        listOf("胡椒", "花椒", "孜然", "辣椒面", "干辣椒", "辣椒段") to 3.0,
        listOf("蒜") to 8.0,
        listOf("姜") to 5.0,
        listOf("葱") to 10.0,
        listOf("香菜", "罗勒") to 5.0,
        listOf("蜂蜜") to 8.0,

        listOf("鸡蛋", "鸭蛋", "鹅蛋", "鹌鹑蛋") to 100.0,
        listOf("米", "面", "粉", "馒头", "面包", "年糕", "燕麦", "粉丝", "粉条") to 80.0,
        listOf("排骨", "五花", "里脊", "肉末", "肉丝", "肉片") to 150.0,
        listOf("肉", "牛", "羊", "猪", "鸡", "鸭", "鹅") to 150.0,
        listOf("鱼", "虾", "蟹", "贝", "蛤", "鱿", "蚝", "螺") to 150.0,
        listOf("蛋") to 50.0,
        listOf("豆腐", "豆干", "腐竹", "豆皮", "千张") to 150.0,
        listOf("奶", "芝士", "黄油", "奶油") to 30.0,
        listOf("木耳", "香菇", "菇", "菌") to 100.0,
        listOf("花生", "腰果", "核桃", "芝麻", "松子") to 20.0,
    )

    /** 没有可用用量时的粗略份量 */
    fun typicalGrams(name: String, seasoning: Boolean): Double {
        for ((keywords, grams) in typicalTable) {
            if (containsAny(name, *keywords.toTypedArray())) return grams
        }
        return if (seasoning) 8.0 else 150.0
    }

    /** 克数、是否推断、是否未知单位 */
    data class Grams(val grams: Double, val inferred: Boolean, val unknownUnit: Boolean)

    /** 种子自带的 grams 列优先；其次用量 × 单位；最后典型份量 */
    fun ingredientGrams(ing: Ingredient): Grams {
        val g = ing.grams
        if (g != null && g > 0) return Grams(g, inferred = false, unknownUnit = false)
        if (ing.amount > 0) {
            gramsFor(ing.name, ing.amount, ing.unit)?.let { return Grams(it, inferred = false, unknownUnit = false) }
            return Grams(typicalGrams(ing.name, ing.seasoning), inferred = true, unknownUnit = true)
        }
        return Grams(typicalGrams(ing.name, ing.seasoning), inferred = true, unknownUnit = false)
    }
}

internal fun containsAny(name: String, vararg subs: String): Boolean =
    subs.any { it.isNotEmpty() && name.contains(it) }
