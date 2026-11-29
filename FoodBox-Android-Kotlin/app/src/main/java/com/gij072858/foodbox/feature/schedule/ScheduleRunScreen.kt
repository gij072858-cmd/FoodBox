package com.gij072858.foodbox.feature.schedule

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.GlassCircle
import com.gij072858.foodbox.core.design.HairlineDivider
import com.gij072858.foodbox.core.design.Haptic
import com.gij072858.foodbox.core.design.LiquidGlassSurface
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.SolidButton
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.RunSession
import com.gij072858.foodbox.core.domain.RunStepSnapshot
import com.gij072858.foodbox.core.domain.SettlePreview
import com.gij072858.foodbox.core.domain.trimFloat
import com.gij072858.foodbox.core.service.schedule.SessionClock
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import com.gij072858.foodbox.feature.shell.GlassSheet
import kotlinx.coroutines.delay

@Composable
fun ScheduleRunScreen(controller: ScheduleController, onBack: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val session = state.session
    val context = LocalContext.current
    val activity = context as Activity
    val lifecycle = LocalLifecycleOwner.current
    val colors = LocalFoodBoxColors.current
    var now by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    var overview by remember { mutableStateOf(false) }
    var seen by remember { mutableStateOf(false) }
    val requestNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }


    BackHandler { onBack() }
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(lifecycle, session) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && session != null) TimerAlarms.sync(context, session)
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(session) {
        if (session != null) seen = true
        else if (seen) onBack()
    }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    if (session == null) return

    fun requestTimerPermissions() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!TimerAlarms.canSchedule(context)) {
            activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 20.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(FoodBoxIcons.Back, onBack, label = "返回")
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).heightIn(min = 52.dp).springClickable { overview = true },
                    verticalArrangement = Arrangement.Center) {
                    val elapsed = SessionClock.clockText(session.elapsedSeconds(now))
                    FoodText(ScheduleMeals.title(session.meal), TypeLevel.Meta, color = colors.inkMuted)
                    FoodText("$elapsed / 约 ${session.totalMinutes}分", TypeLevel.Title)
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(colors.hairline)) {
                        Box(Modifier.fillMaxWidth(((session.step + 1).toFloat() / session.lines.size.coerceAtLeast(1)).coerceIn(0f, 1f))
                            .height(2.dp).background(colors.ink))
                    }
                }
            }
            HangingTimerBar(session, now, controller)
            LyricFlow(session, controller, onHang = { line ->
                controller.hangLine(line)
                requestTimerPermissions()
            }, modifier = Modifier.weight(1f))
            Spacer(Modifier.height(100.dp))
        }
        RunControls(session, controller, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 18.dp))
        if (overview) GlassSheet(true, { overview = false }) {
            Column(Modifier.heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.72f).dp)
                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FoodText("${ScheduleMeals.title(session.meal)} · 开火掌序", TypeLevel.Title)
                session.recipeIds.forEach { id ->
                    val lines = session.lines.withIndex().filter { it.value.recipeId == id }
                    if (lines.isNotEmpty()) {
                        val done = lines.count { it.index < session.step }
                        FoodText("${lines.first().value.recipeName} · $done / ${lines.size}", TypeLevel.Body)
                    }
                }
                val (kcal, protein, carbs) = controller.nutrition(session)
                FoodText("约 ${kcal.toLong()} kcal · 蛋白 ${trimFloat(protein)} g · 碳水 ${trimFloat(carbs)} g",
                    TypeLevel.Meta, color = colors.inkMuted)
                val total = protein + carbs
                if (total > 0) Box(Modifier.fillMaxWidth().height(3.dp).background(colors.hairline)) {
                    Box(Modifier.fillMaxWidth((protein / total).toFloat()).height(3.dp).background(colors.ink))
                }
                Box(Modifier.fillMaxWidth().height(48.dp).springClickable { controller.toggleSound() },
                    contentAlignment = Alignment.CenterStart) {
                    FoodText(if (state.soundMuted) "提示音：关" else "提示音：开", TypeLevel.Body)
                }
            }
        }
        state.preview?.let { preview ->
            SettleBottomSheet(preview, session, onDismiss = controller::dismissSettle, onConfirm = controller::confirmSettle)
        }
        if (state.message.isNotEmpty()) {
            LaunchedEffect(state.message) { delay(2200); controller.clearMessage() }
            LiquidGlassSurface(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 70.dp).height(38.dp),
                backdrop = LocalAmbientBackdrop.current) {
                FoodText(state.message, TypeLevel.Meta, Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

/**
 * 挂起计时胶囊：小钟图标 + 完整菜名 + 剩余时间，不再首字缩写。
 * 整颗可点暂停 / 继续，长按或点叉收回该计时。到点时红字轻晃。
 */
@Composable
private fun HangingTimerBar(session: RunSession, now: Long, controller: ScheduleController) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val springSpec = if (motion == MotionLevel.Off) spring<IntSize>(stiffness = 100_000f)
        else spring(dampingRatio = 0.82f, stiffness = 280f)
    val rowMotion = if (motion == MotionLevel.Off) Modifier else
        Modifier.animateContentSize(spring(dampingRatio = 0.82f, stiffness = 280f))
    AnimatedVisibility(session.hang.isNotEmpty(), enter = expandVertically(springSpec),
        exit = shrinkVertically(springSpec)) {
        Row(Modifier.fillMaxWidth().then(rowMotion)
            .horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            session.hang.forEach { timer ->
                val remaining = (SessionClock.remainingMs(timer, now) / 1000).toInt()
                val due = remaining == 0 && !timer.paused
                val infinite = rememberInfiniteTransition(label = "timerPulse")
                val pulse by infinite.animateFloat(1f, if (due) 1.08f else 1f,
                    infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "timerScale")
                LiquidGlassSurface(Modifier.height(52.dp).graphicsLayer { scaleX = pulse; scaleY = pulse },
                    backdrop = LocalAmbientBackdrop.current) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.height(52.dp).springClickable(shape = CircleShape) { controller.toggleTimer(timer.line) }
                            .padding(start = 12.dp), contentAlignment = Alignment.Center) {
                            FoodIcon(if (timer.paused) FoodBoxIcons.Play else FoodBoxIcons.Clock,
                                size = 16.dp, tint = if (due) colors.danger else colors.inkMuted)
                        }
                        Box(Modifier.height(52.dp).springClickable(shape = CircleShape) { controller.toggleTimer(timer.line) }
                            .padding(start = 8.dp, end = 4.dp), contentAlignment = Alignment.Center) {
                            Column {
                                FoodText(timer.title, TypeLevel.Meta, color = if (due) colors.danger else colors.ink,
                                    maxLines = 1, modifier = Modifier.widthIn(max = 108.dp))
                                FoodText(if (timer.paused) "已暂停" else if (due) "时间到" else "剩 ${SessionClock.clockText(remaining)}",
                                    TypeLevel.Micro, color = colors.inkMuted, maxLines = 1)
                            }
                        }
                        Box(Modifier.size(48.dp).springClickable(shape = CircleShape,
                            onLongClick = { controller.unhang(timer.line) }) { controller.unhang(timer.line) },
                            contentAlignment = Alignment.Center) { FoodIcon(FoodBoxIcons.Close, size = 16.dp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricFlow(session: RunSession, controller: ScheduleController, onHang: (Int) -> Unit,
    modifier: Modifier = Modifier) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val listState = rememberLazyListState()
    LaunchedEffect(session.step) {
        if (motion == MotionLevel.Off) listState.scrollToItem(session.step)
        else listState.animateScrollToItem(session.step)
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val top = maxHeight * 0.40f - 54.dp
        val bottom = maxHeight * 0.60f - 54.dp
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.08f to Color.White,
                    0.92f to Color.White, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = top.coerceAtLeast(0.dp),
                bottom = bottom.coerceAtLeast(0.dp), start = 26.dp, end = 26.dp)) {
            itemsIndexed(session.lines, key = { index, _ -> index }) { index, line ->
                LyricRow(line, index, session.step == index,
                    onClick = { controller.stepTo(index) },
                    onHang = { onHang(index) })
            }
        }
    }
}

@Composable
private fun LyricRow(line: RunStepSnapshot, index: Int, focused: Boolean, onClick: () -> Unit, onHang: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val spec = if (motion == MotionLevel.Off) spring<Float>(stiffness = 100_000f)
        else spring(dampingRatio = 0.82f, stiffness = 280f)
    val alpha by animateFloatAsState(if (focused) 1f else 0.32f, spec, label = "lyricAlpha")
    val scale by animateFloatAsState(if (focused) 1.02f else 0.94f, spec, label = "lyricScale")
    var drag by remember { mutableFloatStateOf(0f) }
    Row(Modifier.fillMaxWidth().heightIn(min = 116.dp)
        .graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale }
        .pointerInput(index, focused, line.waiting) {
            detectHorizontalDragGestures(onHorizontalDrag = { _, delta -> drag += delta },
                onDragEnd = { if (focused && line.waiting && drag < -65f) onHang(); drag = 0f })
        }
        .springClickable(haptic = Haptic.Light, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            FoodText("${line.recipeName} · 第 ${line.stepIndex}/${line.stepsInDish} 步 · ${line.minutes}分",
                TypeLevel.Meta, color = if (focused) colors.inkMuted else colors.inkFaint)
            Spacer(Modifier.height(8.dp))
            FoodText(line.text, if (focused) TypeLevel.Display else TypeLevel.Title, maxLines = if (focused) Int.MAX_VALUE else 3)
            if (focused && line.completionCue.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FoodText(line.completionCue, TypeLevel.Meta, color = colors.inkFaint, maxLines = 1)
            }
        }
        if (focused && line.waiting) {
            Box(Modifier.size(52.dp).springClickable(shape = CircleShape, haptic = Haptic.Strong, onClick = onHang),
                contentAlignment = Alignment.Center) { FoodIcon(FoodBoxIcons.Clock, size = 24.dp) }
        }
    }
}

@Composable
private fun RunControls(session: RunSession, controller: ScheduleController, modifier: Modifier = Modifier) {
    val colors = LocalFoodBoxColors.current
    LiquidGlassSurface(modifier.height(64.dp), backdrop = LocalAmbientBackdrop.current) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Control(FoodBoxIcons.Prev, "上一步", enabled = session.step > 0) { controller.stepTo(session.step - 1) }
            Box(Modifier.width(1.dp).height(26.dp).background(colors.hairline))
            Control(if (session.paused) FoodBoxIcons.Play else FoodBoxIcons.Pause,
                if (session.paused) "继续" else "暂停") { controller.togglePause() }
            Box(Modifier.width(1.dp).height(26.dp).background(colors.hairline))
            if (session.step == session.lines.lastIndex) {
                Box(Modifier.width(72.dp).height(52.dp).semantics { contentDescription = "结算"; role = Role.Button }
                    .clip(CircleShape).background(colors.indicator)
                    .springClickable(shape = CircleShape, haptic = Haptic.Strong) { controller.prepareSettle() },
                    contentAlignment = Alignment.Center) { FoodIcon(FoodBoxIcons.Check, size = 22.dp, tint = colors.onIndicator) }
            } else Control(FoodBoxIcons.Next, "下一步") { controller.stepTo(session.step + 1) }
        }
    }
}

@Composable
private fun Control(icon: Int, label: String,
    enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.width(72.dp).height(52.dp).springClickable(shape = CircleShape, haptic = Haptic.Strong,
        enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        FoodIcon(icon, size = 22.dp, tint = if (enabled) LocalFoodBoxColors.current.ink else LocalFoodBoxColors.current.inkFaint)
    }
}

@Composable
private fun SettleBottomSheet(preview: SettlePreview, session: RunSession,
    onDismiss: () -> Unit, onConfirm: () -> Unit) {
    GlassSheet(true, onDismiss) {
        FoodText("结算", TypeLevel.Title)
        Spacer(Modifier.height(14.dp))
        session.recipeIds.forEach { id ->
            val name = session.lines.firstOrNull { it.recipeId == id }?.recipeName ?: return@forEach
            FoodText(name, TypeLevel.Body)
        }
        Spacer(Modifier.height(10.dp))
        preview.changes.filterNot { it.skipped }.forEach { change ->
            Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) {
                FoodText(change.name, TypeLevel.Body, Modifier.weight(1f))
                FoodText(if (change.precise) "-${trimFloat(change.before - change.after)} ${change.unit}"
                    else "−1档", TypeLevel.Meta)
            }
            HairlineDivider()
        }
        Spacer(Modifier.height(18.dp))
        SolidButton("确认结算", onConfirm)
    }
}
