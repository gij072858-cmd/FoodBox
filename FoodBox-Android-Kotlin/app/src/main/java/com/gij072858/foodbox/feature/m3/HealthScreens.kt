package com.gij072858.foodbox.feature.m3

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.sichu.SichuVocabulary as V
import com.gij072858.foodbox.feature.shell.*
import kotlinx.serialization.json.*
import kotlin.math.roundToInt

private val fieldsSaver = mapSaver<MutableMap<String,String>>(save = { it.toMap() }, restore = { it.mapValues { (_,v) -> v as String }.toMutableMap() })
@Composable private fun rememberFields(seed: Map<String,String>): MutableMap<String,String> {
    val raw = rememberSaveable(saver = fieldsSaver) { seed.toMutableMap() }
    return remember { mutableStateMapOf<String,String>().apply { putAll(raw) } }.also { state -> SideEffect { raw.clear(); raw.putAll(state) } }
}
private fun profileFields(p: SichuProfile) = mapOf("height" to p.heightCm.zeroBlank(), "weight" to p.weightKg.zeroBlank(), "age" to p.age.zeroBlank(),
    "sex" to p.sex, "activity" to p.activityLevel, "targetWeight" to p.targetWeightKg.zeroBlank(), "bodyFat" to if(p.bodyFatPct == 0.0) "" else p.bodyFatPct.toString(),
    "life" to p.lifeStage, "allergens" to p.allergens, "health" to p.healthTags, "stages" to p.healthStages, "healthNote" to p.healthNote,
    "goal" to p.nutritionGoals.ifBlank { p.nutritionGoal }, "target" to p.calorieTarget.zeroBlank(), "restrictions" to p.restrictions,
    "allergy" to p.allergyNote, "ratio" to p.exploreRatio.toString(), "meals" to p.targetMeals)
private fun Int.zeroBlank() = if(this == 0) "" else toString()
private fun parseFields(f: Map<String,String>, base: SichuProfile): SichuProfile {
    fun number(key: String): Int = f[key].orEmpty().let { if(it.isBlank()) 0 else it.toIntOrNull()?.takeIf { n -> n >= 0 } ?: error("请填写有效数字") }
    fun decimal(key: String): Double = f[key].orEmpty().let { if(it.isBlank()) 0.0 else it.toDoubleOrNull()?.takeIf { n -> n.isFinite() && n >= 0 } ?: error("请填写有效数字") }
    val height = number("height"); val weight = number("weight"); val age = number("age")
    require(height in 0..250 && weight in 0..500 && age in 0..120 && decimal("bodyFat") <= 100) { "身体数据超出范围" }
    return base.copy(heightCm = height, weightKg = weight, age = age, sex = f["sex"].orEmpty(), activityLevel = f["activity"].orEmpty(),
        targetWeightKg = number("targetWeight"), bodyFatPct = decimal("bodyFat"), lifeStage = f["life"].orEmpty(), allergens = f["allergens"].orEmpty(),
        healthTags = f["health"].orEmpty(), healthStages = f["stages"].orEmpty(), healthNote = f["healthNote"].orEmpty(),
        nutritionGoals = JsonArray(V.list(f["goal"].orEmpty()).map(::JsonPrimitive)).toString(), nutritionGoal = V.list(f["goal"].orEmpty()).firstOrNull().orEmpty(),
        calorieTarget = number("target"), restrictions = f["restrictions"].orEmpty(), allergyNote = f["allergy"].orEmpty(),
        exploreRatio = decimal("ratio").coerceIn(0.0,1.0), targetMeals = f["meals"].orEmpty())
}

@Composable fun BodyScreen(vm: M3ViewModel, data: M3Data, back: () -> Unit) {
    if(!data.ready) { SubPage("身体档案", back) { item { FoodText("载入中", TypeLevel.Meta) } }; return }
    val f = rememberFields(profileFields(data.body))
    SubPage("身体档案", back, bottomExtra = 112.dp, overlay = { BottomFloat { GlassButton("保存", { vm.action { vm.app.m3.saveBody(parseFields(f,data.body)); back() } }) } }) {
        item { ProfileFields(f, true) }
    }
}

@Composable private fun ProfileFields(f: MutableMap<String,String>, self: Boolean) {
    fun value(key: String) = f[key].orEmpty()
    @Composable fun field(label: String, key: String, numeric: Boolean = false) { FormLabel(label); InputBox(value(key), { f[key] = it }, label, numeric = numeric); FormGap() }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GlassSection {
            FoodText("基础数据", TypeLevel.Title)
            Spacer(Modifier.height(14.dp))
            val fields = listOf("height" to "身高 cm", "weight" to "体重 kg", "age" to "年龄")
            BoxWithConstraints {
                if (maxWidth < 240.dp || LocalDensity.current.fontScale > 1.25f) {
                    Column { fields.forEach { (key, label) -> field(label, key, true) } }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        fields.forEach { (key, label) ->
                            Column(Modifier.weight(1f)) {
                                FormLabel(label)
                                InputBox(value(key), { f[key] = it }, "", numeric = true)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Options("性别", V.SexOptions, value("sex")) { f["sex"] = it }
            Options("活动量", V.ActivityOptions, value("activity")) { f["activity"] = it }
            Options("生理阶段", V.LifeStageOptions, value("life")) { f["life"] = it }
            Spacer(Modifier.height(12.dp))
            field("目标体重 kg", "targetWeight", true)
            FormLabel("体脂率 %")
            InputBox(value("bodyFat"), { f["bodyFat"] = it }, "选填", numeric = true)
        }
        GlassSection {
            FoodText("忌口过敏", TypeLevel.Title)
            if (self) Options("忌口", V.RestrictionOptions, value("restrictions"), true) { f["restrictions"] = it }
            Options("过敏原", V.AllergenOptions, value("allergens"), true) { f["allergens"] = it }
            if (self) {
                FormLabel("其他过敏食材")
                InputBox(value("allergy"), { f["allergy"] = it }, "选填")
            }
        }
        GlassSection {
            FoodText("健康状况", TypeLevel.Title)
            Options("健康标签", V.HealthTagOptions, value("health"), true) { f["health"] = it }
            val stageOptions = mapOf("gout" to listOf("goutAcute" to "急性发作期", "goutRemission" to "缓解期"),
                "diabetes" to listOf("dmPoor" to "血糖控制差", "dmFair" to "控制一般", "dmGood" to "控制良好"),
                "hypertension" to listOf("htnMild" to "轻度", "htnSevere" to "重度"),
                "gastro" to listOf("giUlcer" to "胃溃疡", "giReflux" to "反流", "giIbs" to "肠易激"),
                "kidneyLiver" to listOf("kidneyDisease" to "慢性肾病", "liverDisease" to "肝病"), "hyperlipidemia" to listOf("lipidSevere" to "重度"))
            val stages = runCatching { Json.parseToJsonElement(value("stages")).jsonObject }.getOrDefault(JsonObject(emptyMap()))
            V.list(value("health")).forEach { tag -> Options(V.label(V.HealthTagOptions,tag), listOf("unset" to "未分期") + stageOptions[tag].orEmpty(), stages[tag]?.jsonPrimitive?.content ?: "unset") { stage -> f["stages"] = JsonObject(stages + (tag to JsonPrimitive(stage))).toString() } }
            FormLabel("健康备注")
            InputBox(value("healthNote"), { f["healthNote"] = it }, "选填")
        }
        GlassSection {
            FoodText("营养目标", TypeLevel.Title)
            Options("目标", V.GoalOptions, value("goal"), true) { f["goal"] = it }
            FormLabel("自定热量 kcal")
            InputBox(value("target"), { f["target"] = it }, "选填", numeric = true)
            if (self) Options("目标餐段", V.MealSlotOptions, value("meals"), true) { f["meals"] = it }
        }
        if (self) {
            GlassSection {
                val ratio = value("ratio").toFloatOrNull()?.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0.3f
                ExploreRatioSlider(ratio) { f["ratio"] = it.toString() }
            }
        }
    }
}

@Composable
private fun ExploreRatioSlider(ratio: Float, onChange: (Float) -> Unit) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumbSize = 26.dp
    var dragging by remember { mutableStateOf(false) }
    val change by rememberUpdatedState(onChange)
    val shown by animateFloatAsState(ratio, if (dragging) snap() else FoodBoxMotion.spatial(motion), label = "ratioFill")
    fun ratioAt(x: Float, width: Int, inset: Float): Float {
        val position = ((x - inset) / (width - inset * 2f).coerceAtLeast(1f)).coerceIn(0f, 1f)
        return if (rtl) 1f - position else position
    }
    Row(Modifier.fillMaxWidth()) {
        FoodText("探索比例", TypeLevel.Title, Modifier.weight(1f).alignByBaseline())
        FoodText("${(ratio * 100).roundToInt()}%", TypeLevel.Title, Modifier.alignByBaseline(), color = colors.inkMuted)
    }
    Spacer(Modifier.height(8.dp))
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = "探索比例"
                progressBarRangeInfo = ProgressBarRangeInfo(ratio, 0f..1f)
                setProgress { change(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(rtl) {
                detectTapGestures { change(ratioAt(it.x, size.width, thumbSize.toPx() / 2f)) }
            }
            .pointerInput(rtl) {
                detectDragGestures(
                    onDragStart = {
                        dragging = true
                        change(ratioAt(it.x, size.width, thumbSize.toPx() / 2f))
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                ) { event, _ ->
                    event.consume()
                    change(ratioAt(event.position.x, size.width, thumbSize.toPx() / 2f))
                }
            },
    ) {
        val travel = (maxWidth - thumbSize).coerceAtLeast(0.dp)
        Box(
            Modifier.align(Alignment.CenterStart).offset(x = thumbSize / 2)
                .width(travel).height(8.dp).clip(CircleShape).background(fieldFill()),
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                scaleX = shown.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
            }.glassPill(CircleShape))
        }
        FrostedGlassSurface(
            modifier = Modifier.align(Alignment.CenterStart)
                .offset { IntOffset((travel.toPx() * shown.coerceIn(0f, 1f)).roundToInt(), 0) }
                .size(thumbSize),
            shape = CircleShape,
            backdrop = LocalAmbientBackdrop.current,
            tint = colors.panelTint,
            blurRadius = GlassDefaults.LiquidBlur,
            shadow = false,
        ) {}
    }
}

@Composable internal fun MemberEditor(vm: M3ViewModel, member: MemberProfile, done: () -> Unit) {
    val seed = SichuProfile(heightCm = member.heightCm, weightKg = member.weightKg, age = member.age, sex = member.sex, activityLevel = member.activityLevel,
        targetWeightKg = member.targetWeightKg, bodyFatPct = member.bodyFatPct, lifeStage = member.lifeStage, allergens = member.allergens,
        healthTags = member.healthTags, healthStages = member.healthStages, healthNote = member.healthNote, nutritionGoal = member.nutritionGoal,
        nutritionGoals = member.nutritionGoals, calorieTarget = member.calorieTarget)
    val f = rememberFields(profileFields(seed) + mapOf("name" to member.name, "role" to member.role))
    val height = (LocalConfiguration.current.screenHeightDp * 0.76f).dp
    Column(Modifier.fillMaxWidth().heightIn(max = height).imePadding()) {
        FoodText("同桌成员", TypeLevel.Title)
        Spacer(Modifier.height(12.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            InputBox(f["name"].orEmpty(), { f["name"] = it }, "称呼")
            Options("成员", listOf("adult" to "成人", "kid" to "儿童", "elder" to "长辈"), f["role"].orEmpty()) { f["role"] = it }
            ProfileFields(f, false)
        }
        Spacer(Modifier.height(12.dp))
        SolidButton("保存", { vm.action {
            val p = parseFields(f, seed)
            vm.app.m3.saveMember(member.copy(name = f["name"].orEmpty(), role = f["role"].orEmpty(), heightCm = p.heightCm, weightKg = p.weightKg, age = p.age,
                sex = p.sex, activityLevel = p.activityLevel, targetWeightKg = p.targetWeightKg, bodyFatPct = p.bodyFatPct, lifeStage = p.lifeStage, allergens = p.allergens,
                healthTags = p.healthTags, healthStages = p.healthStages, healthNote = p.healthNote, nutritionGoal = p.nutritionGoal, nutritionGoals = p.nutritionGoals, calorieTarget = p.calorieTarget)); done()
        } })
    }
}
