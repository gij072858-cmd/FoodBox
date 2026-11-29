package com.gij072858.foodbox.core.domain

// 对照 FoodBox-Go internal/app/m6_settings.go 的 prefsData；存储键名保持一致

enum class MotionLevel(val wire: String) {
    Full("full"),
    Lite("lite"),
    Off("off");

    companion object {
        /** 非 lite/off 一律回落 full，与桌面端一致 */
        fun of(wire: String?): MotionLevel = when (wire) {
            "lite" -> Lite
            "off" -> Off
            else -> Full
        }
    }
}

enum class ThemeMode(val wire: String) {
    Auto("auto"),
    Light("light"),
    Dark("dark");

    companion object {
        fun of(wire: String?): ThemeMode = when (wire) {
            "light" -> Light
            "dark" -> Dark
            else -> Auto
        }
    }
}

data class Prefs(
    val motion: MotionLevel = MotionLevel.Full,
    val theme: ThemeMode = ThemeMode.Auto,
    /** 桌面端 kero_theme；安卓端暂只保存，不参与配色 */
    val keroTheme: String = "",
    /** 旧数据无此键即仓库关闭；首次使用需在设置里自行打开 */
    val pantryOff: Boolean = true,
)
