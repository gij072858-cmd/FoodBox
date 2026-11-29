package com.gij072858.foodbox.feature.m3

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.service.sichu.SichuVocabulary as V
import kotlinx.serialization.json.*

@Composable fun OnboardingScreen(vm: M3ViewModel, data: M3Data, first: Boolean, back: () -> Unit, done: () -> Unit) {
    if(!data.ready) return
    val old = data.user
    var step by rememberSaveable { mutableIntStateOf(0) }
    var stove by rememberSaveable { mutableIntStateOf(old.stoveCount.coerceIn(1,4)) }
    var cookware by rememberSaveable { mutableStateOf(runCatching { Json.parseToJsonElement(old.cookware).jsonObject.filterValues { it.jsonPrimitive.intOrNull?.let { it > 0 } == true }.keys.joinToString(",") }.getOrDefault("")) }
    val mix = runCatching { Json.parseToJsonElement(old.householdMix).jsonObject }.getOrDefault(JsonObject(emptyMap()))
    var adults by rememberSaveable { mutableIntStateOf(mix["adult"]?.jsonPrimitive?.intOrNull ?: old.householdSize) }
    var kids by rememberSaveable { mutableIntStateOf(mix["kid"]?.jsonPrimitive?.intOrNull ?: 0) }
    var elders by rememberSaveable { mutableIntStateOf(mix["elder"]?.jsonPrimitive?.intOrNull ?: 0) }
    var spicy by rememberSaveable { mutableStateOf(old.spicy) }
    var salt by rememberSaveable { mutableStateOf(old.saltiness) }
    var restrictions by rememberSaveable { mutableStateOf(old.restrictions) }
    var allergy by rememberSaveable { mutableStateOf(old.allergyNote) }
    var saving by remember { mutableStateOf(false) }
    fun finish(skip: Boolean) {
        if(saving) return
        saving = true
        vm.action { try {
            val profile = if(skip) old.copy(onboarded = true) else old.copy(stoveCount = stove,
                cookware = buildJsonObject { V.list(cookware).forEach { put(it,1) } }.toString(),
                householdSize = adults+kids+elders, householdMix = buildJsonObject { put("adult",adults); put("kid",kids); put("elder",elders) }.toString(),
                spicy = spicy,saltiness = salt,restrictions = restrictions,allergyNote = allergy,onboarded = true)
            vm.app.m3.saveUser(profile); done()
        } finally { saving = false } }
    }
    BackHandler { if(step > 0) step-- else if(first) finish(true) else back() }
    val motion = LocalMotionLevel.current
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp),verticalAlignment = Alignment.CenterVertically) {
            if(!first) TextTap("取消",back) else FoodText("食匣",TypeLevel.Meta)
            Spacer(Modifier.weight(1f)); TextTap("跳过",{ finish(true) },enabled = !saving)
        }
        AnimatedContent(step,Modifier.fillMaxSize().padding(top = 72.dp,bottom = 100.dp),transitionSpec = {
            FoodBoxMotion.tabEnter(motion,targetState > initialState) togetherWith FoodBoxMotion.tabExit(motion,targetState > initialState)
        },label = "onboardingStep") { current ->
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).verticalScroll(rememberScrollState())) {
                FoodText("${current+1} / 4",TypeLevel.Meta); Spacer(Modifier.height(12.dp))
                FoodText(listOf("厨房","家人","口味","准备开饭")[current],TypeLevel.Display); Spacer(Modifier.height(32.dp))
                when(current) {
                    0 -> {
                        NumberWheel("灶台数",stove,1..4,{ stove = it },Modifier.fillMaxWidth())
                        SectionTitle("锅具")
                        Options("可多选",listOf("wok" to "炒锅","pot" to "汤锅","pan" to "平底锅","steamer" to "蒸锅","nonstickPan" to "不粘锅","clayPot" to "砂锅","riceCooker" to "电饭煲","airFryer" to "空气炸锅","oven" to "烤箱","microwave" to "微波炉"),cookware,true) { cookware = it }
                    }
                    1 -> {
                        NumberWheels(
                            WheelColumn("成人",adults,0..20) { adults = it },
                            WheelColumn("儿童",kids,0..20) { kids = it },
                            WheelColumn("长辈",elders,0..20) { elders = it },
                        )
                    }
                    2 -> {
                        Options("辣度",V.SpicyOptions,spicy) { spicy = it }; Options("咸淡",V.SaltOptions,salt) { salt = it }
                        HairlineDivider(); SectionTitle("忌口")
                        Options("可多选",V.RestrictionOptions,restrictions,true) { restrictions = it }
                        InputBox(allergy,{ allergy = it },"过敏食材")
                    }
                    3 -> {
                        Metric("灶台","$stove 个"); Spacer(Modifier.height(24.dp)); Metric("家人","${adults+kids+elders} 人")
                        Spacer(Modifier.height(24.dp)); Metric("口味",V.label(V.SpicyOptions,spicy)+" · "+V.label(V.SaltOptions,salt))
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if(step > 0) GlassCircle(FoodBoxIcons.Back,{ step-- })
            GlassButton(if(step == 3) "确认进入" else "下一步",{ if(step == 3) finish(false) else step++ },enabled = !saving && (step != 1 || adults+kids+elders > 0))
        }
    }
}
