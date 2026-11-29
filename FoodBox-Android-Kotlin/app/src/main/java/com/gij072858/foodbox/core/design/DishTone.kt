package com.gij072858.foodbox.core.design

/**
 * 种子里 14 个主料归为 5 类（分组规则对照 FoodBox-Go internal/app/recipe_mark.go）。
 * 只用作无图时的占位：一个类别字，浅墨衬在细线底上，不用图标、不着色。
 */
enum class DishTone(val mark: String) {
    Other("菜"),
    Meat("肉"),
    Sea("鲜"),
    Veg("蔬"),
    Egg("蛋"),
    Grain("面");

    companion object {
        fun of(mainCategory: String): DishTone = when (mainCategory) {
            "猪肉", "牛肉", "羊肉", "鸡肉", "鸭肉", "禽肉" -> Meat
            "鱼类", "虾蟹贝", "其他海鲜" -> Sea
            "蔬菜", "菌菇" -> Veg
            "蛋类", "豆制品" -> Egg
            "主食", "面点" -> Grain
            else -> Other
        }
    }
}
