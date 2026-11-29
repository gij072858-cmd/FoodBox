package com.gij072858.foodbox.feature.recipes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.BigNumber
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.FrostedGlassSurface
import com.gij072858.foodbox.core.design.LocalAmbientBackdrop
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.LocalMotionLevel
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.fieldFill
import com.gij072858.foodbox.core.domain.trimFloat
import com.gij072858.foodbox.core.service.nutrition.Coverage
import com.gij072858.foodbox.core.service.nutrition.DishNutrition
import com.gij072858.foodbox.core.service.nutrition.PurineLevel
import kotlin.math.roundToInt

private val Protein = Color(0xFF4A90C2)
private val Fat = Color(0xFFE8553A)
private val Carb = Color(0xFFF2B33D)

/**
 * 营养区：大号 kcal + 嘌呤 / 在库两个小值；下方三根玻璃条（蛋白 / 脂肪 / 碳水），
 * 条长按能量占比，轨道为毛玻璃，填充为半透色玻璃 + 顶部高光，进入时弹簧长出。
 */
@Composable
fun NutritionStrip(
    nutrition: DishNutrition?,
    requiredHave: Int,
    requiredTotal: Int,
    pantryOff: Boolean,
) {
    val colors = LocalFoodBoxColors.current
    val n = nutrition?.nutrients
    Row(verticalAlignment = Alignment.Bottom) {
        if (n != null && n.hasData) {
            Column {
                BigNumber("${n.kcal.roundToInt()}", unit = "kcal / 份")
                if (n.coverage != Coverage.FULL) FoodText("估算", TypeLevel.Micro, color = colors.inkFaint)
            }
        } else {
            FoodText("暂无营养数据", TypeLevel.Meta, color = colors.inkFaint)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            val purine = nutrition?.purine ?: PurineLevel.Unknown
            Block("嘌呤", purine.label, if (purine == PurineLevel.High) colors.danger else colors.ink)
            if (!pantryOff && requiredTotal > 0) {
                Block("在库", "$requiredHave/$requiredTotal", colors.ink)
            }
        }
    }
    if (n != null && n.hasData) {
        Spacer(Modifier.height(18.dp))
        val p = n.proteinG * 4
        val f = n.fatG * 9
        val c = n.carbG * 4
        val total = (p + f + c).takeIf { it > 0 } ?: 1.0
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassBar("蛋白", n.proteinG, (p / total).toFloat(), Protein)
            GlassBar("脂肪", n.fatG, (f / total).toFloat(), Fat)
            GlassBar("碳水", n.carbG, (c / total).toFloat(), Carb)
        }
    }
}

/** 标签 + 值的小块：淡墨底，不着强调色 */
@Composable
private fun Block(label: String, value: String, valueColor: Color) {
    val colors = LocalFoodBoxColors.current
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(fieldFill())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FoodText(label, TypeLevel.Micro, color = colors.inkMuted, maxLines = 1)
        FoodText(value, TypeLevel.Title, color = valueColor, maxLines = 1)
    }
}

/** 一根玻璃条：左侧名称，中间毛玻璃轨道内一段半透色玻璃，右侧克数 */
@Composable
private fun GlassBar(label: String, grams: Double, share: Float, tint: Color) {
    val colors = LocalFoodBoxColors.current
    val motion = LocalMotionLevel.current
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val grow by animateFloatAsState(
        targetValue = if (shown) share.coerceIn(0f, 1f) else 0f,
        animationSpec = if (motion == com.gij072858.foodbox.core.domain.MotionLevel.Off) {
            spring(stiffness = 100_000f)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 160f)
        },
        label = "macroGrow",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        FoodText(label, TypeLevel.Meta, Modifier.width(36.dp), color = colors.inkMuted, maxLines = 1)
        FrostedGlassSurface(
            modifier = Modifier
                .weight(1f)
                .height(18.dp),
            shape = CircleShape,
            backdrop = LocalAmbientBackdrop.current,
            shadow = false,
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .padding(2.dp)
                    .fillMaxHeight()
                    .fillMaxWidth(grow.coerceAtLeast(0.001f))
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            0f to tint.copy(alpha = 0.78f),
                            1f to tint.copy(alpha = 0.52f),
                        ),
                    )
                    .border(0.5.dp, Color.White.copy(alpha = if (colors.isDark) 0.25f else 0.6f), CircleShape),
            )
        }
        Spacer(Modifier.width(10.dp))
        FoodText(trimFloat(grams) + " g", TypeLevel.Meta, Modifier.width(52.dp), maxLines = 1)
    }
}
