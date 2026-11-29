package com.gij072858.foodbox.core.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 全局色板；业务代码只经 [LocalFoodBoxColors] 取色 */
@Immutable
data class FoodBoxColors(
    val isDark: Boolean,
    /** 弥散底色：每个一级 Tab 一组四色（三个光斑 + 基底），切 Tab 时相邻两组插值 */
    val palettes: List<List<Color>>,
    val ink: Color,
    val inkMuted: Color,
    val inkFaint: Color,
    /** 强调色：番茄红。只用于极少数文字强调，不做实底 */
    val accent: Color,
    /** 强调色浅底：玻璃上的暖色调叠层 */
    val accentSoft: Color,
    val onAccent: Color,
    /** 玻璃叠色 */
    val glassTint: Color,
    /** 弹层与弹窗叠色：比胶囊更实，保证正文可读 */
    val panelTint: Color,
    /** 弹层遮罩 */
    val scrim: Color,
    /** 开关与选中态：墨色实底，不再用强调色 */
    val indicator: Color,
    val onIndicator: Color,
    /** 底栏选中透镜：玻璃高光叠色与亮边 */
    val pill: Color,
    val pillEdge: Color,
    val hairline: Color,
    /** 极少数高危状态条 */
    val danger: Color,
    /** 状态点：能做 / 差一点 */
    val ok: Color,
    val near: Color,
    /** 收藏星标：已收藏时的暖黄 */
    val star: Color,
)

private val TomatoLight = Color(0xFFE8553A)
private val TomatoDark = Color(0xFFFF7A5C)
private val InkLight = Color(0xFF1A1412)
private val InkDark = Color(0xFFF6F2EF)

val LightColors = FoodBoxColors(
    isDark = false,
    palettes = listOf(
        // 仓库：青柠
        listOf(Color(0xFFDDF2C8), Color(0xFFCDEFE2), Color(0xFFFFF4CC), Color(0xFFFBFAF3)),
        // 菜式：杏桃
        listOf(Color(0xFFFFD9B8), Color(0xFFFFC9BA), Color(0xFFFFF1D6), Color(0xFFFFF8F0)),
        // AI：薰衣草
        listOf(Color(0xFFE4D9FF), Color(0xFFFFD8E4), Color(0xFFD6E8FF), Color(0xFFFAF8FF)),
        // 计时：琥珀
        listOf(Color(0xFFFFE2A8), Color(0xFFF8CFA0), Color(0xFFFFF3DD), Color(0xFFFFFAF0)),
    ),
    ink = InkLight,
    inkMuted = InkLight.copy(alpha = 0.62f),
    inkFaint = InkLight.copy(alpha = 0.38f),
    accent = TomatoLight,
    accentSoft = TomatoLight.copy(alpha = 0.10f),
    onAccent = Color.White,
    glassTint = Color.White.copy(alpha = 0.32f),
    panelTint = Color.White.copy(alpha = 0.62f),
    scrim = Color(0xFF2A1A14).copy(alpha = 0.24f),
    indicator = InkLight.copy(alpha = 0.86f),
    onIndicator = Color.White,
    pill = Color.White.copy(alpha = 0.55f),
    pillEdge = Color.White.copy(alpha = 0.85f),
    hairline = InkLight.copy(alpha = 0.10f),
    danger = Color(0xFFC2412D),
    ok = Color(0xFF3FA34D),
    near = Color(0xFFE8A33A),
    star = Color(0xFFF2B21B),
)

val DarkColors = FoodBoxColors(
    isDark = true,
    palettes = listOf(
        listOf(Color(0xFF16241A), Color(0xFF102420), Color(0xFF242113), Color(0xFF0B0E0C)),
        listOf(Color(0xFF2E1C10), Color(0xFF2E1713), Color(0xFF261E11), Color(0xFF120D0A)),
        listOf(Color(0xFF1C1733), Color(0xFF2C1724), Color(0xFF131D2F), Color(0xFF0D0B14)),
        listOf(Color(0xFF2E2310), Color(0xFF2E1C11), Color(0xFF251F13), Color(0xFF110E09)),
    ),
    ink = InkDark,
    inkMuted = InkDark.copy(alpha = 0.64f),
    inkFaint = InkDark.copy(alpha = 0.36f),
    accent = TomatoDark,
    accentSoft = TomatoDark.copy(alpha = 0.14f),
    onAccent = Color.White,
    glassTint = Color.White.copy(alpha = 0.08f),
    panelTint = Color(0xFF1C1714).copy(alpha = 0.66f),
    scrim = Color.Black.copy(alpha = 0.40f),
    indicator = InkDark.copy(alpha = 0.90f),
    onIndicator = Color(0xFF1A1412),
    pill = Color.White.copy(alpha = 0.14f),
    pillEdge = Color.White.copy(alpha = 0.28f),
    hairline = InkDark.copy(alpha = 0.10f),
    danger = Color(0xFFE5684F),
    ok = Color(0xFF5CC46A),
    near = Color(0xFFF2B85A),
    star = Color(0xFFFFC93C),
)

val LocalFoodBoxColors = staticCompositionLocalOf { LightColors }
