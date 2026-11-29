package com.gij072858.foodbox.core.service.nutrition

// 对照 FoodBox-Go internal/services/nutrition/purine.go
// 表里查不到、关键词也不认识的名字保持「未覆盖」，绝不当作低嘌呤

enum class PurineLevel(val label: String) {
    Unknown("未覆盖"),
    Low("低"),
    Medium("中"),
    High("高");

    /** 合并多样食材时的排序；未覆盖不参与 */
    val severity: Int
        get() = when (this) {
            Low -> 1
            Medium -> 2
            High -> 3
            Unknown -> 0
        }

    companion object {
        fun ofLabel(s: String): PurineLevel = entries.firstOrNull { it.label == s } ?: Unknown
    }
}

object Purine {
    /** 未加载附表时的临床常用切点：低 <50，中 50–150，高 ≥150 mg/100 g */
    const val DEFAULT_LOW_BELOW = 50.0
    const val DEFAULT_MEDIUM_BELOW = 150.0

    /** 急性痛风期每日上限 */
    const val ACUTE_CAP_MG = 150.0

    fun levelFromMg(mg: Double): PurineLevel = levelFromMg(mg, DEFAULT_LOW_BELOW, DEFAULT_MEDIUM_BELOW)

    internal fun levelFromMg(mg: Double, lowBelow: Double, mediumBelow: Double): PurineLevel = when {
        mg < lowBelow -> PurineLevel.Low
        mg < mediumBelow -> PurineLevel.Medium
        else -> PurineLevel.High
    }

    private val kwHigh = arrayOf(
        "内脏", "肝", "腰子", "腰花", "脑", "肥肠", "猪肠", "大肠", "牛肚", "毛肚",
        "鸡胗", "鸭胗", "鸡心", "猪心", "鸭肠", "血旺", "鸭血", "猪血",
        "老火汤", "高汤", "浓汤", "肉汤", "骨汤", "火锅汤", "卤汤", "鸡汤", "汤底",
        "沙丁", "凤尾鱼", "鲭鱼", "鲱鱼", "鱼籽", "鱼子", "鱼卵", "带鱼",
        "虾", "虾米", "虾皮", "蟹", "贝", "蛤", "蚬", "扇贝", "生蚝", "牡蛎", "蛏子",
        "花甲", "鲍", "啤酒", "酵母", "鸡精", "浓缩",
    )

    /** 禽类写全（鸡肉而非鸡），让 鸡蛋 保持低 */
    private val kwMedium = arrayOf(
        "猪", "牛", "羊", "里脊", "排骨", "五花", "肉末", "肉丝", "肉片", "腊肉", "香肠", "火腿",
        "鸡肉", "鸡胸", "鸡翅", "鸡腿", "鸡爪", "鸡脖", "鸭肉", "鸭掌", "鹅肉", "鹌鹑", "乳鸽",
        "鱼", "鲫", "鲤", "鲈", "鳕", "黄鱼", "鲳", "鲅", "罗非", "鳝", "鳗", "龙利",
        "鱿鱼", "章鱼", "墨鱼", "海参",
        "黄豆", "豆腐", "豆干", "豆皮", "腐竹", "千张", "豆浆", "豆豉", "纳豆",
        "香菇", "紫菜", "海带", "裙带菜", "芦笋", "菠菜", "菜花", "西兰花", "蘑菇", "平菇",
        "花生", "腰果", "葵花籽",
    )

    private val kwLow = arrayOf(
        "蛋", "牛奶", "酸奶", "奶粉", "奶酪", "芝士", "黄油", "炼乳",
        "米", "面", "馒头", "面包", "粉丝", "粉条", "土豆", "红薯", "山药", "南瓜", "芋头", "玉米",
        "白菜", "生菜", "油麦菜", "娃娃菜", "黄瓜", "冬瓜", "丝瓜", "苦瓜", "茄子", "番茄",
        "西红柿", "青椒", "胡萝卜", "白萝卜", "洋葱", "芹菜", "莲藕", "豆芽", "木耳", "银耳",
        "金针菇", "苹果", "梨", "香蕉", "橙", "柠檬", "葡萄", "西瓜", "桃", "草莓", "枣",
        "食用油", "盐", "糖", "醋", "酱油", "淀粉", "葱", "姜", "蒜",
    )

    /** 按 高 → 中 → 低 检查，猪肝 读作高而不是中 */
    fun keywordLevel(name: String): PurineLevel = when {
        containsAny(name, *kwHigh) -> PurineLevel.High
        containsAny(name, *kwMedium) -> PurineLevel.Medium
        containsAny(name, *kwLow) -> PurineLevel.Low
        else -> PurineLevel.Unknown
    }
}
