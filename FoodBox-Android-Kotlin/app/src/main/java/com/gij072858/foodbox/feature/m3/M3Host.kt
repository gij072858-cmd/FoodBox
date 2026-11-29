package com.gij072858.foodbox.feature.m3

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.feature.shell.*

@Composable fun M3Host(page: String, argument: String, prefs: Prefs, actions: PrefActions,
    back: () -> Unit, open: (String) -> Unit, recipe: (Recipe) -> Unit, probe: () -> Unit, onboarded: () -> Unit = back,
    sharedViewModel: M3ViewModel? = null) {
    val vm = sharedViewModel ?: appViewModel { M3ViewModel(it) }
    val data by vm.data.collectAsStateWithLifecycle()
    if (sharedViewModel == null) ToastEvents(vm.events)
    when {
        page == "aggregate" -> AggregateContent(vm,data,SecondaryKind.of(argument),back,open)
        page == "body" -> BodyScreen(vm,data,back)
        page == "members" -> MembersScreen(vm,data,back,{ open("body") })
        page.startsWith("day/") -> JournalScreen(vm,data,page.substringAfter("day/"),back)
        page == "review" -> ReviewScreen(vm,data,back)
        page == "profile/edit" -> ProfileEditScreen(vm,data,back)
        page.startsWith("shelf/") -> ShelfScreen(vm,data,back,recipe)
        page == "cooked" -> CookedScreen(data,back,recipe)
        page == "settings" -> SettingsScreen(vm,prefs,actions,back,open,probe)
        page == "ai" -> SecretScreen(vm,back)
        page == "onboarding" -> OnboardingScreen(vm,data,argument == "first",back,onboarded)
        page == "licenses" -> LicenseScreen(vm,back)
    }
}

@Composable private fun AggregateContent(vm: M3ViewModel, data: M3Data, initial: SecondaryKind, back: () -> Unit, open: (String) -> Unit) {
    val selected = initial.ordinal.coerceIn(0, 2)
    val pageState = rememberSaveableStateHolder()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val motion = LocalMotionLevel.current
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(selected,transitionSpec = { FoodBoxMotion.tabEnter(motion,targetState > initialState) togetherWith FoodBoxMotion.tabExit(motion,targetState > initialState) },label = "aggregateTab") { tab ->
            pageState.SaveableStateProvider(tab) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp, top + 72.dp, 24.dp, bottom + 32.dp)) {
                    item {
                        FoodText(listOf("食历", "营养", "我的")[tab], TypeLevel.Display)
                        Spacer(Modifier.height(24.dp))
                        if (data.ready) when (tab) {
                            0 -> FeedContent(data, open)
                            1 -> NutritionContent(vm, data, open)
                            2 -> ProfileContent(data, open)
                        }
                    }
                }
            }
        }
        TopFade(); BackCapsule(back)
    }
}

@Composable private fun LicenseScreen(vm: M3ViewModel, back: () -> Unit) {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { vm.app.assetSource.open("licenses/FoodBox.txt").use { it.readBytes().decodeToString() } } }
    SubPage("开源协议",back) {
        item { FoodText(text,TypeLevel.Meta); SectionTitle("第三方组件"); FoodText("AndroidX · Apache-2.0\nKotlin / kotlinx · Apache-2.0\nOkHttp · Apache-2.0\nCoil · Apache-2.0\nAndroidLiquidGlass · Apache-2.0\nLucide 图标 · 见随附许可",TypeLevel.Meta) }
    }
}
