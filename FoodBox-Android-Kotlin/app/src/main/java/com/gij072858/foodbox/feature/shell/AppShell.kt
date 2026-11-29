package com.gij072858.foodbox.feature.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.data.prefs.PrefsStore
import com.gij072858.foodbox.core.design.ActionRow
import com.gij072858.foodbox.core.design.AtmosphericBackdrop
import com.gij072858.foodbox.core.design.BackCapsule
import com.gij072858.foodbox.core.design.FoodBoxMotion
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalBackdropBase
import com.gij072858.foodbox.core.design.LocalContentBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.LocalPillTone
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.core.domain.ThemeMode
import com.gij072858.foodbox.feature.m3.M3ViewModel
import com.gij072858.foodbox.feature.pantry.CatalogScreen
import com.gij072858.foodbox.feature.pantry.PantryDest
import com.gij072858.foodbox.feature.pantry.PantryDetailScreen
import com.gij072858.foodbox.feature.pantry.PantryScreen
import com.gij072858.foodbox.feature.pantry.ShoppingScreen
import com.gij072858.foodbox.feature.pantry.StarterScreen
import com.gij072858.foodbox.feature.recipes.RecipeDetailScreen
import com.gij072858.foodbox.feature.recipes.RecipeEditorScreen
import com.gij072858.foodbox.feature.recipes.RecipeListScreen
import com.gij072858.foodbox.feature.schedule.ScheduleController
import com.gij072858.foodbox.feature.schedule.ScheduleRunScreen
import com.gij072858.foodbox.feature.schedule.ScheduleScreen
import com.gij072858.foodbox.feature.shell.probe.ProbeRow
import com.gij072858.foodbox.feature.shell.probe.ProbeScreen
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 偏好写入；在壳的协程作用域里执行 */
@Stable
class PrefActions(private val scope: CoroutineScope, private val store: PrefsStore) {
    val setPantryOff: (Boolean) -> Unit = { scope.launch { store.setPantryOff(it) } }
    val setMotion: (Int) -> Unit = { i -> scope.launch { store.setMotion(MotionLevel.entries[i]) } }
    val setTheme: (Int) -> Unit = { i -> scope.launch { store.setTheme(ThemeMode.entries[i]) } }
}

/**
 * 全局壳。分层（自下而上）：
 * 1. 环境光层：只画弥散底色，录入 ambient 背景源（被下一层盖住）
 * 2. 内容层：弥散底色 + 导航页面，录入 content 背景源
 * 3. 悬浮层：底栏胶囊、顶栏胶囊、弹层、视频层、轻提示，采样 content 背景源
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppShell(app: FoodBoxApp, prefs: Prefs) {
    val motion = LocalMotionLevel.current
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val onMain = entry?.destination?.hasRoute<MainRoute>() == true
    val onPhotoDetail = entry?.destination?.hasRoute<RecipeRoute>() == true ||
        entry?.destination?.hasRoute<PantryItemRoute>() == true
    val onAggregate = entry?.destination?.hasRoute<AggregateRoute>() == true
    val m3Page = entry?.takeIf { it.destination.hasRoute<M3Route>() }?.toRoute<M3Route>()?.page
    val activeKind = if (onAggregate) {
        val aggregate = requireNotNull(entry)
        val active by aggregate.savedStateHandle.getStateFlow(
            "section", aggregate.toRoute<AggregateRoute>().kind,
        ).collectAsStateWithLifecycle()
        SecondaryKind.of(active)
    } else SecondaryKind.Settings.takeIf { m3Page == "settings" }
    val sichu = appViewModel { M3ViewModel(it) }
    // 食历和日记共用已加载的数据，编辑页进场时直接使用当前快照。
    val aggregate = appViewModel(key = "aggregate") { M3ViewModel(it) }
    val scope = rememberCoroutineScope()
    val actions = remember(scope) { PrefActions(scope, app.prefs) }
    val toast = remember { ToastState() }
    val overlay = remember { OverlayState() }
    val schedule = remember(app) { ScheduleController(app) }
    LaunchedEffect(prefs.pantryOff) { schedule.setPantryOff(prefs.pantryOff) }
    var dotOverride by rememberSaveable { mutableStateOf(false) }
    val queueCount by app.repository.observeQueueCount().collectAsStateWithLifecycle(initialValue = 0)
    val queueDot = dotOverride || queueCount > 0

    val tabs = MainTab.visible(prefs.pantryOff)
    var selected by rememberSaveable { mutableStateOf(MainTab.Pantry) }
    LaunchedEffect(tabs) { if (selected !in tabs) selected = tabs.first() }
    val focus = tabs.indexOf(selected).coerceAtLeast(0)

    val ambient = rememberLayerBackdrop()
    val content = rememberLayerBackdrop()

    val palettes = LocalFoodBoxColors.current.palettes
    // 滑块色调跟随当前 Tab 的主光斑色，切 Tab 时渐变
    val pillTone by animateColorAsState(
        palettes[selected.ordinal.coerceIn(0, palettes.lastIndex)][0],
        spring(dampingRatio = 1f, stiffness = 300f),
        label = "pillTone",
    )
    CompositionLocalProvider(
        LocalBackdropBase provides palettes[selected.ordinal.coerceIn(0, palettes.lastIndex)][3],
        LocalPillTone provides pillTone,
        LocalAmbientBackdrop provides ambient,
        LocalContentBackdrop provides content,
        LocalToast provides toast,
        LocalOverlay provides overlay,
    ) {
        ToastEvents(aggregate.events)
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().layerBackdrop(ambient)) {
                AtmosphericBackdrop(focusIndex = focus, tabCount = tabs.size, paletteIndex = selected.ordinal)
            }
            Box(Modifier.fillMaxSize().layerBackdrop(content)) {
                AtmosphericBackdrop(focusIndex = focus, tabCount = tabs.size, paletteIndex = selected.ordinal)
                SharedTransitionLayout {
                    val shared = this
                    NavHost(
                        navController = nav,
                        startDestination = SplashRoute,
                        modifier = Modifier.fillMaxSize(),
                        enterTransition = { FoodBoxMotion.pushEnter(motion) },
                        exitTransition = { FoodBoxMotion.coveredExit(motion) },
                        popEnterTransition = { FoodBoxMotion.uncoveredEnter(motion) },
                        popExitTransition = { FoodBoxMotion.pushExit(motion) },
                    ) {
                        composable<SplashRoute> {
                            SplashScreen(app.seedImporter) {
                                scope.launch {
                                    val user = app.m3.user.first()
                                    if (user.onboarded) nav.navigate(MainRoute) { popUpTo(SplashRoute) { inclusive = true } }
                                    else nav.navigate(M3Route("onboarding", "first")) { popUpTo(SplashRoute) { inclusive = true } }
                                }
                            }
                        }
                        composable<MainRoute> {
                            val scopes = SharedScopes(shared, this)
                            AnimatedContent(
                                targetState = selected,
                                transitionSpec = {
                                    val forward = targetState.ordinal > initialState.ordinal
                                    FoodBoxMotion.tabEnter(motion, forward) togetherWith
                                        FoodBoxMotion.tabExit(motion, forward)
                                },
                                label = "mainTab",
                            ) { tab ->
                                when (tab) {
                                    MainTab.Pantry -> PantryScreen(
                                        scopes = scopes,
                                        onOpenItem = { route -> nav.navigate(route) { launchSingleTop = true } },
                                        onOpen = { dest ->
                                            when (dest) {
                                                PantryDest.Catalog -> nav.navigate(PantryCatalogRoute)
                                                PantryDest.Starter -> nav.navigate(PantryStarterRoute)
                                                PantryDest.Shopping -> nav.navigate(PantryShoppingRoute)
                                            }
                                        },
                                        // 仓库临期入口复用私厨配餐页
                                        onCook = { sichu.policy = 1; selected = MainTab.Sichu },
                                    )
                                    MainTab.Recipe -> RecipeListScreen(
                                        scopes = scopes,
                                        onOpen = { row -> nav.navigate(RecipeRoute(row.id, row.name, row.tone.name, row.image.orEmpty())) },
                                    )
                                    MainTab.Schedule -> ScheduleScreen(schedule,
                                        onRun = { nav.navigate(ScheduleRunRoute) { launchSingleTop = true } },
                                        onShopping = { nav.navigate(PantryShoppingRoute) })
                                    MainTab.Sichu -> com.gij072858.foodbox.feature.m3.SichuScreen(sichu, prefs.pantryOff,
                                        open = { nav.navigate(M3Route(it)) }, onSchedule = { selected = MainTab.Schedule })
                                }
                            }
                        }
                        composable<AggregateRoute> { back ->
                            val section by back.savedStateHandle.getStateFlow(
                                "section", back.toRoute<AggregateRoute>().kind,
                            ).collectAsStateWithLifecycle()
                            val kind = SecondaryKind.of(section)
                            com.gij072858.foodbox.feature.m3.M3Host(
                                page = if(kind == SecondaryKind.Settings) "settings" else "aggregate", argument = kind.name,
                                prefs = prefs, actions = actions, back = { nav.popBackStack() }, open = { nav.navigate(M3Route(it)) },
                                recipe = { nav.navigate(RecipeRoute(it.id,it.name)) }, probe = { nav.navigate(ProbeRoute) },
                                sharedViewModel = aggregate)
                        }
                        composable<M3Route> { back ->
                            val route = back.toRoute<M3Route>()
                            com.gij072858.foodbox.feature.m3.M3Host(route.page,route.argument,prefs,actions,
                                back = { nav.popBackStack() }, open = { nav.navigate(M3Route(it)) },
                                recipe = { nav.navigate(RecipeRoute(it.id,it.name)) }, probe = { nav.navigate(ProbeRoute) },
                                sharedViewModel = aggregate.takeIf { route.page.startsWith("day/") },
                                onboarded = {
                                    if(route.argument == "first") nav.navigate(MainRoute) { popUpTo(M3Route("onboarding","first")) { inclusive = true } }
                                    else nav.popBackStack()
                                })
                        }
                        composable<RecipeRoute> { back ->
                            RecipeDetailScreen(
                                route = back.toRoute<RecipeRoute>(),
                                scopes = SharedScopes(shared, this),
                            )
                        }
                        composable<RecipeEditRoute> { back ->
                            val id = back.toRoute<RecipeEditRoute>().id
                            RecipeEditorScreen(
                                id = id,
                                onBack = { nav.popBackStack() },
                                onSaved = { savedId, name ->
                                    nav.popBackStack()
                                    // 新建的菜直接进详情；编辑的回到原详情
                                    if (id == 0L) nav.navigate(RecipeRoute(savedId, name))
                                },
                            )
                        }
                        composable<PantryItemRoute> { back ->
                            PantryDetailScreen(
                                route = back.toRoute<PantryItemRoute>(),
                                scopes = SharedScopes(shared, this),
                            )
                        }
                        composable<PantryCatalogRoute> {
                            CatalogScreen(
                                scopes = SharedScopes(shared, this),
                                onBack = { nav.popBackStack() },
                                onOpenItem = { route -> nav.navigate(route) { launchSingleTop = true } },
                            )
                        }
                        composable<PantryStarterRoute> { StarterScreen(onBack = { nav.popBackStack() }) }
                        composable<PantryShoppingRoute> { ShoppingScreen(onBack = { nav.popBackStack() }) }
                        composable<SchedulePrepRoute> {
                            ScheduleScreen(schedule, { nav.navigate(ScheduleRunRoute) { launchSingleTop = true } },
                                onShopping = { nav.navigate(PantryShoppingRoute) }, initialSegment = 1,
                                onBack = { nav.popBackStack() })
                        }
                        composable<ScheduleRunRoute> { ScheduleRunScreen(schedule, onBack = { nav.popBackStack() }) }
                        composable<ProbeRoute> {
                            ProbeHost(
                                app = app,
                                prefs = prefs,
                                actions = actions,
                                queueDot = queueDot,
                                scopes = SharedScopes(shared, this),
                                onQueueDot = { dotOverride = it },
                                onBack = { nav.popBackStack() },
                                onOpenRecipe = { row -> nav.navigate(RecipeRoute(row.id, row.name)) },
                            )
                        }
                    }
                }
            }

            FloatingNavCapsule(
                tabs = tabs,
                selected = selected,
                onSelect = { selected = it },
                queueDot = queueDot,
                shown = onMain && (selected != MainTab.Sichu || !sichu.result),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            )
            // 与工具胶囊同层，采样头图和滚动后的页面，避免录制层采样自身。
            AnimatedVisibility(
                visible = onPhotoDetail,
                modifier = Modifier.align(Alignment.TopStart),
                enter = fadeIn(FoodBoxMotion.alphaSpec(motion)),
                exit = fadeOut(FoodBoxMotion.alphaSpec(motion)),
            ) {
                BackCapsule(
                    onBack = {
                        val current = nav.currentDestination
                        if (current?.hasRoute<RecipeRoute>() == true || current?.hasRoute<PantryItemRoute>() == true) {
                            nav.popBackStack()
                        }
                    },
                    backdrop = content,
                    enabled = onPhotoDetail,
                )
            }
            TopUtilityCapsule(
                shown = entry != null && entry?.destination?.hasRoute<SplashRoute>() != true &&
                    entry?.destination?.hasRoute<ScheduleRunRoute>() != true && m3Page != "onboarding",
                destination = entry?.id,
                active = activeKind,
                onOpen = { kind ->
                    val current = nav.currentBackStackEntry
                    val parent = nav.previousBackStackEntry
                    when {
                        kind == activeKind -> Unit
                        kind == SecondaryKind.Settings -> nav.navigate(M3Route("settings")) { launchSingleTop = true }
                        onAggregate -> current?.savedStateHandle?.set("section", kind.name)
                        m3Page == "settings" && parent?.destination?.hasRoute<AggregateRoute>() == true -> {
                            parent.savedStateHandle["section"] = kind.name
                            nav.popBackStack()
                        }
                        else -> nav.navigate(AggregateRoute(kind.name)) { launchSingleTop = true }
                    }
                },
            )

            OverlayHosts(overlay)
            GlassToastHost(toast, Modifier.align(Alignment.TopCenter))
        }
    }
}

/** M0 验收台，移到「设置 › 调试」；弹层、弹窗、轻提示改走壳级弹层 */
@Composable
private fun ProbeHost(
    app: FoodBoxApp,
    prefs: Prefs,
    actions: PrefActions,
    queueDot: Boolean,
    scopes: SharedScopes,
    onQueueDot: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenRecipe: (ProbeRow) -> Unit,
) {
    val overlay = LocalOverlay.current
    val toast = LocalToast.current
    val rows by produceState(emptyList<ProbeRow>(), app) {
        app.repository.observeRecipes(30)
            .map { list ->
                list.map { r ->
                    ProbeRow(
                        id = r.id,
                        name = r.name,
                        category = r.mainCategory,
                        duration = r.durationText,
                        image = app.images.firstImage(r.ingredients.map { it.name }),
                    )
                }
            }
            .flowOn(Dispatchers.IO)
            .collect { value = it }
    }
    Box(Modifier.fillMaxSize()) {
        ProbeScreen(
            rows = rows,
            prefs = prefs,
            queueDot = queueDot,
            actions = actions,
            scopes = scopes,
            onQueueDot = onQueueDot,
            onSheet = {
                overlay.showSheet {
                    FoodText("筛选", TypeLevel.Title)
                    Spacer(Modifier.height(8.dp))
                    listOf("十分钟内", "下饭菜", "汤羹").forEachIndexed { i, label ->
                        ActionRow(label) {
                            overlay.hideSheet()
                            toast.show(label)
                        }
                        if (i < 2) HairlineDivider()
                    }
                }
            },
            onDialog = {
                overlay.ask(ConfirmRequest(title = "清空队列", confirm = "清空", danger = true, body = "不可撤销") {
                    toast.show("已清空")
                })
            },
            onToast = { toast.show("已加入掌序") },
            onOpenRecipe = onOpenRecipe,
        )
        BackCapsule(onBack, Modifier.align(Alignment.TopStart))
    }
}
