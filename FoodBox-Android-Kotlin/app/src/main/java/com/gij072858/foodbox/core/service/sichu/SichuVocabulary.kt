package com.gij072858.foodbox.core.service.sichu

import kotlinx.serialization.json.*

/** Writable vocabulary and keyword tables copied from the read-only Go source. */
object SichuVocabulary {
    val SexOptions = listOf("male" to "男", "female" to "女")
    val ActivityOptions = listOf("sedentary" to "久坐少动", "light" to "轻度活动", "moderate" to "中度活动", "active" to "高强度活动", "veryActive" to "极高强度")
    val LifeStageOptions = listOf("" to "无特殊阶段", "preparingPregnancy" to "备孕", "pregnancyEarly" to "孕早期", "pregnancyMid" to "孕中期", "pregnancyLate" to "孕晚期", "lactation" to "哺乳期", "menopause" to "更年期", "adolescence" to "青少年发育期", "postSurgery" to "术后恢复期")
    val SpicyOptions = listOf("" to "不限", "none" to "不辣", "mild" to "微辣", "medium" to "中辣", "hot" to "重辣")
    val SaltOptions = listOf("" to "不限", "light" to "清淡", "moderate" to "适中", "heavy" to "重口")
    val GoalOptions = listOf("balanced" to "均衡", "fatLoss" to "减脂", "muscleGain" to "增肌", "sugarControl" to "控糖", "lowPurine" to "低嘌呤")
    val MealSlotOptions = listOf("breakfast" to "早餐", "lunch" to "午餐", "dinner" to "晚餐")
    val HealthTagOptions = listOf("diabetes" to "糖尿病", "hypertension" to "高血压", "gout" to "痛风", "hyperlipidemia" to "高血脂", "gastro" to "肠胃病", "kidneyLiver" to "肾病/肝病")
    val AllergenOptions = listOf("peanut" to "花生", "treeNut" to "坚果", "shellfish" to "甲壳类", "fish" to "鱼类", "egg" to "蛋类", "milk" to "奶类", "soy" to "大豆", "wheat" to "小麦/麸质", "lactose" to "乳糖不耐受", "gluten" to "麸质不耐受")
    val RestrictionOptions = listOf("vegetarian" to "吃斋", "halal" to "清真", "allergy" to "过敏")
    val porkKeywords = listOf("猪肉", "猪", "五花", "里脊", "培根", "火腿", "腊肠", "排骨", "猪蹄", "猪油", "梅花肉")
    val alcoholKeywords = listOf("啤酒", "米酒", "酒糟", "醉", "朗姆", "红酒炖")
    val meatKeywords = listOf("肉", "鸡", "鸭", "鹅", "鸽", "鱼", "虾", "蟹", "贝", "蛤", "鲍", "螺", "蚝", "蛋", "排骨", "培根", "火腿", "香肠")
    val allergenKeywords = mapOf(
        "peanut" to listOf<String>("花生"),
        "treeNut" to listOf<String>("核桃", "腰果", "杏仁", "榛子", "开心果", "夏威夷果", "松子", "巴旦木", "碧根果", "坚果"),
        "shellfish" to listOf<String>("虾", "蟹", "龙虾", "贝", "蛤", "蚬", "扇贝", "生蚝", "蚝", "鲍", "花甲", "蛏子", "淡菜", "皮皮虾"),
        "fish" to listOf<String>("鱼", "鲈", "鲫", "鲤", "鲑", "三文鱼", "鳕", "带鱼", "黄鱼", "龙利", "鳗", "鳝", "鲳", "鲅", "金枪", "沙丁", "鱿鱼", "章鱼", "墨鱼", "鳜", "鲶", "罗非"),
        "egg" to listOf<String>("蛋"),
        "milk" to listOf<String>("牛奶", "奶", "黄油", "奶油", "芝士", "奶酪", "炼乳", "酸奶", "乳酪", "淡奶油"),
        "soy" to listOf<String>("大豆", "黄豆", "豆腐", "豆浆", "豆干", "腐竹", "豆皮", "酱油", "豆瓣", "豆豉", "毛豆", "豆芽"),
        "wheat" to listOf<String>("小麦", "面粉", "面条", "馒头", "面包", "饺皮", "馄饨皮", "意面", "拉面", "面筋", "蛋糕", "饼干", "方便面", "乌冬", "挂面", "面"),
        "lactose" to listOf<String>("牛奶", "奶", "酸奶", "炼乳", "乳酪", "芝士", "奶酪", "淡奶油"),
        "gluten" to listOf<String>("小麦", "面粉", "面条", "馒头", "面包", "饺皮", "馄饨皮", "意面", "拉面", "面筋", "蛋糕", "饼干", "方便面", "乌冬", "挂面", "面"),
    )
    val healthKeywords = mapOf(
        "diabetes" to listOf<String>("白米", "糯米", "年糕", "糖", "蜂蜜", "土豆", "红薯", "紫薯", "南瓜", "粉条", "粉丝", "粥", "拔丝", "甜羹", "糖醋"),
        "hypertension" to listOf<String>("咸菜", "酱菜", "腌", "腊肉", "香肠", "火腿", "豆腐乳", "榨菜"),
        "gout" to listOf<String>("内脏", "腰子", "肝", "脑花", "老火汤", "高汤", "浓汤", "啤酒", "花甲", "蛤蜊", "生蚝"),
        "hyperlipidemia" to listOf<String>("油炸", "酥", "肥肉", "五花肉", "猪油", "黄油", "奶油", "炸"),
        "gastro" to listOf<String>("辣", "花椒", "胡椒", "酒", "油炸", "腌", "酸辣"),
        "kidneyLiver" to listOf<String>("内脏", "腰子", "肝", "老火汤", "高汤", "浓汤", "腊肉", "香肠", "火腿", "咸菜", "腐乳"),
    )
    val healthStageKeywords = mapOf(
        "goutAcute" to listOf<String>("牛", "羊", "猪", "鸭", "内脏", "沙丁", "凤尾", "鲭", "贝", "虾", "蟹", "蛤", "生蚝"),
        "dmPoor" to listOf<String>("糖", "蜜", "甜", "拔丝", "粥", "糕"),
        "htnSevere" to listOf<String>("酱油", "生抽", "老抽", "蚝油", "味精", "鸡精", "豆瓣", "豆豉", "腐乳", "咸", "酱"),
        "giUlcer" to listOf<String>("辣", "酸", "油炸", "硬", "粗粮"),
        "giReflux" to listOf<String>("辣", "酸", "油炸", "咖啡", "巧克力", "薄荷"),
        "giIbs" to listOf<String>("洋葱", "蒜", "韭菜", "豆", "奶", "麦"),
        "kidneyDisease" to listOf<String>("内脏", "浓汤", "高汤", "腌", "咸"),
        "liverDisease" to listOf<String>("酒", "油炸", "肥肉", "霉"),
        "lipidSevere" to listOf<String>("油炸", "肥肉", "猪油", "黄油", "奶油"),
        "goutRemission" to listOf<String>(),
        "dmFair" to listOf<String>("糖", "蜜", "拔丝"),
        "dmGood" to listOf<String>("糖", "蜜"),
        "htnMild" to listOf<String>("咸菜", "酱菜", "腌"),
    )
    fun name(options: List<Pair<String,String>>, value: String) = options.firstOrNull { it.first == value.trim() || it.second == value.trim() }?.first ?: value.trim()
    fun label(options: List<Pair<String,String>>, value: String) = options.firstOrNull { it.first == value }?.second ?: value
    fun list(raw: String): List<String> = if (raw.trim().startsWith("[")) runCatching { Json.parseToJsonElement(raw).jsonArray.map { it.jsonPrimitive.content } }.getOrElse { emptyList() } else raw.split(Regex("[,，、;；\\s　]+")).filter { it.isNotBlank() }.distinct()
    fun names(options: List<Pair<String,String>>, raw: String) = list(raw).map { name(options,it) }.filter { n -> options.any { it.first == n } }.distinct()
}
