package com.gij072858.foodbox.core.design

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.core.domain.ThemeMode

/** 提供色板、5 档字号与动效档位 */
@Composable
fun FoodBoxTheme(prefs: Prefs, content: @Composable () -> Unit) {
    val dark = when (prefs.theme) {
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
        ThemeMode.Auto -> isSystemInDarkTheme()
    }
    // 系统栏图标明暗跟随应用主题，而非系统夜间模式（应用强制浅色时系统夜间会给出白色图标）
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(
        LocalFoodBoxColors provides if (dark) DarkColors else LightColors,
        LocalFoodBoxType provides FoodBoxTypography.Default,
        // 动效档位不再开放设置，固定完整；系统「移除动画」时仍自动关闭
        LocalMotionLevel provides resolveMotion(com.gij072858.foodbox.core.domain.MotionLevel.Full),
        content = content,
    )
}
