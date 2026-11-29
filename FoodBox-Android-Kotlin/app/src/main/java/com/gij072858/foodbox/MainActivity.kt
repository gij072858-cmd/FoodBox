package com.gij072858.foodbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.FoodBoxTheme
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.feature.shell.AppShell

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 三键导航栏也不加系统遮罩，弥散底色铺满
        window.isNavigationBarContrastEnforced = false
        val app = application as FoodBoxApp
        setContent {
            val prefs by app.prefs.prefs.collectAsStateWithLifecycle(initialValue = Prefs())
            FoodBoxTheme(prefs) {
                AppShell(app = app, prefs = prefs)
            }
        }
    }
}
