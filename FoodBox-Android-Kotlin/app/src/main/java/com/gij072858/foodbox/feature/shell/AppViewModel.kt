package com.gij072858.foodbox.feature.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gij072858.foodbox.FoodBoxApp
import kotlinx.coroutines.flow.Flow

/** 手写依赖注入：ViewModel 的依赖一律从 [FoodBoxApp] 取 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (FoodBoxApp) -> VM,
): VM {
    val app = LocalContext.current.applicationContext as FoodBoxApp
    return viewModel(key = key, factory = viewModelFactory { initializer { create(app) } })
}

/** 把 ViewModel 的一次性提示转给顶部轻提示 */
@Composable
fun ToastEvents(events: Flow<String>) {
    val toast = LocalToast.current
    LaunchedEffect(events) { events.collect { toast.show(it) } }
}
