package com.gij072858.foodbox.feature.m3

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.gij072858.foodbox.core.data.PrivatePhotos
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.nutrition.*
import com.gij072858.foodbox.core.service.review.*
import java.io.File
import java.time.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun FeedContent(data: M3Data, open: (String) -> Unit) {
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selectedText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val month = YearMonth.parse(monthText)
    val selected = LocalDate.parse(selectedText)
    val counts = remember(data.records) { ReviewService.countByDay(data.records) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTap(FoodBoxIcons.Back,{ monthText = month.minusMonths(1).toString() },Modifier.semantics { contentDescription = "上个月" })
        FoodText(
            "${month.year} 年 ${month.monthValue} 月",
            TypeLevel.Title,
            modifier = Modifier.weight(1f),
        )
        IconTap(FoodBoxIcons.Chevron,{ monthText = month.plusMonths(1).toString() },Modifier.semantics { contentDescription = "下个月" })
        IconTap(FoodBoxIcons.Chart,{ open("review") },Modifier.semantics { contentDescription = "年度回顾" })
    }
    Row { listOf("一","二","三","四","五","六","日").forEach { FoodText(it,TypeLevel.Meta,Modifier.weight(1f),align = androidx.compose.ui.text.style.TextAlign.Center) } }
    val offset = month.atDay(1).dayOfWeek.value - 1
    repeat((offset + month.lengthOfMonth() + 6) / 7) { week ->
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { weekday ->
                val day = week * 7 + weekday - offset + 1
                Box(Modifier.weight(1f).height(48.dp),contentAlignment = Alignment.Center) {
                    if(day in 1..month.lengthOfMonth()) {
                        val date = month.atDay(day); val chosen = date == selected
                        val colors = LocalFoodBoxColors.current
                        Column(Modifier.size(40.dp).clip(CircleShape).background(if(chosen) colors.indicator else androidx.compose.ui.graphics.Color.Transparent)
                            .semantics { contentDescription = "$date，${counts[date] ?: 0} 道菜"; this.selected = chosen }
                            .springClickable(shape = CircleShape) { selectedText = date.toString() },horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            FoodText(day.toString(),TypeLevel.Body,color = if(chosen) colors.onIndicator else colors.ink)
                            if(date in counts) Box(Modifier.size(4.dp).clip(CircleShape).background(if(chosen) colors.onIndicator else colors.accent))
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(20.dp)); HairlineDivider()
    SectionTitle("${selected.monthValue} 月 ${selected.dayOfMonth} 日",trailing = { IconTap(FoodBoxIcons.Edit,{ open("day/$selected") },Modifier.semantics { contentDescription = "编辑开饭日记" }) })
    val records = data.records.filter { ReviewService.date(it) == selected }
    if(records.isEmpty()) FoodText("还没有开饭记录",TypeLevel.Meta,color = LocalFoodBoxColors.current.inkMuted)
    records.forEach { record -> FoodText(data.recipes.firstOrNull { it.id == record.recipeId }?.name ?: "已删除的菜式",TypeLevel.Title,Modifier.padding(vertical = 12.dp)) }
    val journal = data.journals.firstOrNull { it.date == selectedText }
    if(!journal?.note.isNullOrBlank()) FoodText(journal!!.note,TypeLevel.Body,Modifier.padding(vertical = 12.dp))
    journal?.photoPaths?.firstOrNull()?.let { path -> if(File(path).isFile) AsyncImage(File(path),"当日日记照片",Modifier.fillMaxWidth().height(180.dp),contentScale = ContentScale.Crop) }
}

private val weekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@Composable fun JournalScreen(vm: M3ViewModel, data: M3Data, date: String, back: () -> Unit) {
    val day = remember(date) { LocalDate.parse(date) }
    val title = "${day.monthValue} 月 ${day.dayOfMonth} 日"
    if (!data.ready) {
        SubPage(title, back, bottomExtra = 112.dp) {}
        return
    }
    val recordIds = remember(day, data.records) {
        data.records.filter { ReviewService.date(it) == day }.map { it.id }
    }
    val dishCount = recordIds.size
    val old = data.journals.firstOrNull { it.date == date } ?: CookJournal(date = date)
    var note by rememberSaveable(date) { mutableStateOf(old.note) }
    var photos by rememberSaveable(date) { mutableStateOf(ArrayList(old.photoPaths)) }
    var copying by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if(uri != null) {
        copying = true; vm.action { try { photos = ArrayList(photos + PrivatePhotos.copy(vm.app,uri)) } finally { copying = false } }
    } }
    // 标题两行：日期大字 + 下一行周几·开饭道数（小一号）
    SubPage(title,
        back,
        subtitle = "${weekdays[day.dayOfWeek.value - 1]} · ${if (dishCount > 0) "开饭 $dishCount 道" else "还没开饭"}",
        bottomExtra = 112.dp, overlay = { BottomFloat {
        GlassButton("保存日记",{ vm.action { vm.app.m3.saveJournal(old.copy(note = note,photoPaths = photos,
            recordIds = recordIds)); back() } },enabled = !copying)
    } }) {
        item {
            SectionTitle("开饭日记")
            Spacer(Modifier.height(8.dp))
            InputBox(note,{ note = it },"记下这一餐",singleLine = false, minLines = 5)
            Spacer(Modifier.height(12.dp))
            JournalPhotos(
                photos = photos,
                copying = copying,
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemove = { photos = ArrayList(photos - it) },
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** 日记照片：横向缩略图，最前是圆形玻璃加号；每张右上角小叉移除 */
@Composable private fun JournalPhotos(photos: List<String>, copying: Boolean, onPick: () -> Unit, onRemove: (String) -> Unit) {
    val colors = LocalFoodBoxColors.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 注意：此处不能用 LiquidGlassSurface——SubPage 转场动画期间采样 LocalContentBackdrop
        // 会与转场图层形成采样反馈循环，渲染树无限递归（RenderThread SIGSEGV）
        Box(
            Modifier.size(48.dp).glassPill(CircleShape)
                .springClickable(shape = CircleShape, enabled = !copying, onClick = onPick)
                .semantics { contentDescription = "添加照片" },
            contentAlignment = Alignment.Center,
        ) {
            if (copying) Spinner() else FoodIcon(FoodBoxIcons.Plus, size = 20.dp)
        }
        photos.forEach { path ->
            Box(Modifier.size(88.dp).clip(RoundedCornerShape(18.dp)).background(colors.hairline)) {
                if (File(path).isFile) {
                    AsyncImage(File(path), "日记照片", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    FoodText("原设备", TypeLevel.Micro, Modifier.align(Alignment.Center), color = colors.inkMuted)
                }
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp)
                        .clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                        .springClickable(shape = CircleShape) { onRemove(path) }
                        .semantics { contentDescription = "移除照片" },
                    contentAlignment = Alignment.Center,
                ) {
                    FoodIcon(FoodBoxIcons.Close, size = 14.dp, tint = Color.White)
                }
            }
        }
    }
}

@Composable fun Bars(values: List<Double?>, labels: List<String>, selected: Int, change: (Int) -> Unit) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val progress by animateFloatAsState(if(entered) 1f else 0f,FoodBoxMotion.spatial(LocalMotionLevel.current),label = "chartGrow")
    val colors = LocalFoodBoxColors.current
    val max = values.filterNotNull().maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = labels.zip(values).joinToString { "${it.first} ${it.second?.toInt() ?: "无记录"}" } }
        .pointerInput(values) { detectTapGestures { if(values.isNotEmpty()) change((it.x / (size.width / values.size)).toInt().coerceIn(values.indices)) } }) {
        if(values.isEmpty()) return@Canvas
        val step = size.width / values.size
        drawLine(colors.hairline,Offset(0f,size.height),Offset(size.width,size.height),0.5.dp.toPx())
        values.forEachIndexed { i, value ->
            if (value == null) return@forEachIndexed
            val h = (value/max * (size.height-8.dp.toPx()) * progress.coerceIn(0f,1f)).toFloat().coerceAtLeast(1f)
            drawRoundRect(if(i == selected) colors.ink else colors.ink.copy(alpha = 0.32f),Offset(step*i + step*0.35f,size.height-h),Size(step*0.3f,h),CornerRadius(2.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth()) { labels.forEachIndexed { i,label ->
        Box(Modifier.weight(1f).height(44.dp).springClickable { change(i) },contentAlignment = Alignment.Center) { FoodText(label,TypeLevel.Micro,maxLines = 1) }
    } }
}

@Composable fun ReviewScreen(vm: M3ViewModel, data: M3Data, back: () -> Unit) {
    val years = (ReviewService.years(data.records) + LocalDate.now().year).distinct().sortedDescending()
    var year by rememberSaveable { mutableIntStateOf(LocalDate.now().year) }
    var selected by rememberSaveable { mutableIntStateOf(LocalDate.now().monthValue-1) }
    val stats by produceState<YearReview?>(null,data.records,data.recipes,year) { value = withContext(Dispatchers.Default) { ReviewService.build(data.records,data.recipes.associateBy { it.id },year) } }
    SubPage("年度回顾",back) {
        item {
            Options("年份",years.map { it.toString() to it.toString() },year.toString()) { year = it.toInt() }
            stats?.let { s ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                    Metric("开饭天数",s.days.toString(),Modifier.weight(1f)); Metric("做过菜式",s.dishes.toString(),Modifier.weight(1f)); Metric("最长连续",s.longestStreak.toString(),Modifier.weight(1f)); Metric("菜系",s.cuisines.size.toString(),Modifier.weight(1f))
                }
                SectionTitle("每月开饭"); FoodText("${selected+1} 月 · ${s.months[selected]} 道",TypeLevel.Meta)
                Bars(s.months.map { it.toDouble() },(1..12).map { it.toString() },selected) { selected = it }
                SectionTitle("最常做")
                s.top.forEach { dish -> RankLine(dish.name,dish.count.toString(),dish.count.toFloat()/(s.top.firstOrNull()?.count ?: 1)) }
                SectionTitle("菜系分布")
                s.cuisines.forEach { (label,n) -> RankLine(label,n.toString(),n.toFloat()/s.dishes.coerceAtLeast(1)) }
            }
        }
    }
}
@Composable fun RankLine(name: String, value: String, fraction: Float) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row { FoodText(name,TypeLevel.Body,Modifier.weight(1f)); FoodText(value,TypeLevel.Meta) }
        Spacer(Modifier.height(8.dp)); ProgressLine(fraction)
    }
}

@Composable
fun NutritionContent(vm: M3ViewModel, data: M3Data, open: (String) -> Unit) {
    val report by produceState<IntakeReport?>(null, data.records, data.recipes) {
        value = withContext(Dispatchers.Default) {
            NutritionService.analyze(data.records, data.recipes.associateBy { it.id }, vm.app.nutrition)
        }
    }
    val energy = remember(data.body) { NutritionService.energy(data.body) }
    var day by rememberSaveable { mutableIntStateOf(6) }
    var metric by rememberSaveable { mutableIntStateOf(0) }
    val intake = report ?: return
    val today = intake.today.estimate
    val colors = LocalFoodBoxColors.current
    val calorieTarget = energy.targetKcal.takeIf { it > 0 } ?: data.body.calorieTarget
    GlassSection {
        FoodText("今日摄入", TypeLevel.Title)
        Spacer(Modifier.height(8.dp))
        BigNumber(today?.kcal?.toInt()?.toString() ?: "—", unit = "kcal")
        if (calorieTarget > 0) {
            FoodText("目标 $calorieTarget kcal", TypeLevel.Meta, color = colors.inkMuted)
            if (today != null) {
                Spacer(Modifier.height(12.dp))
                ProgressLine((today.kcal / calorieTarget).toFloat())
            }
        } else {
            ActionRow("完善档案") { open("body") }
        }
        Spacer(Modifier.height(12.dp))
        listOf(
            Triple("蛋白质", today?.proteinG, energy.proteinG),
            Triple("脂肪", today?.fatG, energy.fatG),
            Triple("碳水", today?.carbG, energy.carbG),
        ).forEachIndexed { index, (label, value, target) ->
            val grams = value?.toInt()?.let { "$it g" } ?: "—"
            val targetLabel = if (target > 0) " · 目标 $target g" else ""
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FoodText(label, TypeLevel.Body, Modifier.weight(1f))
                FoodText(grams + targetLabel, TypeLevel.Meta, color = colors.inkMuted)
            }
            ProgressLine(if (value != null && target > 0) (value / target).toFloat() else 0f,
                listOf(colors.ok, colors.near, colors.accent)[index])
        }
    }
    SectionTitle("最近 7 天")
    val selected = intake.days[day]
    val dayTotal = selected.estimate?.kcal?.toInt()?.let { "$it kcal" } ?: "—"
    FoodText("${selected.date.monthValue} 月 ${selected.date.dayOfMonth} 日 · $dayTotal", TypeLevel.Meta, color = colors.inkMuted)
    Bars(intake.days.map { it.estimate?.kcal }, intake.days.map { it.date.dayOfMonth.toString() }, day) { day = it }
    Spacer(Modifier.height(12.dp))
    GlassSection {
        val focus = intake.days.firstOrNull { it.date == intake.focus }
        val amount = focus?.purineEstimate
        FoodText("嘌呤负荷", TypeLevel.Title)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val label = if (amount == null) "—" else "${amount.toInt()} mg · ${intake.purine.label}"
            FoodText(label, TypeLevel.Body)
            if (focus != null && amount != null) {
                FoodText("${focus.date.monthValue} 月 ${focus.date.dayOfMonth} 日", TypeLevel.Meta, color = colors.inkMuted)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            listOf(colors.ok, colors.near, colors.danger).forEachIndexed { index, color ->
                val active = amount != null && intake.purine.severity == index + 1
                Box(Modifier.weight(1f).height(3.dp).background(color.copy(alpha = if (active) 1f else 0.34f)))
            }
        }
    }
    SectionTitle("食材贡献")
    TextTabs(listOf("热量", "蛋白", "嘌呤"), metric, { metric = it }, compact = true)
    val rows = when (metric) { 1 -> intake.topProtein; 2 -> intake.topPurine; else -> intake.topKcal }
    for (row in rows) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FoodText(row.name, TypeLevel.Body, Modifier.weight(1f))
            val value = when (metric) {
                1 -> "${row.proteinG.toInt()} g"
                2 -> "${row.purineMg.toInt()} mg"
                else -> "${row.kcal.toInt()} kcal"
            }
            FoodText(value, TypeLevel.Meta, color = colors.inkMuted)
        }
    }
    if (rows.isEmpty()) FoodText("还没有可估算的摄入", TypeLevel.Meta, Modifier.padding(top = 16.dp), color = colors.inkMuted)
}
