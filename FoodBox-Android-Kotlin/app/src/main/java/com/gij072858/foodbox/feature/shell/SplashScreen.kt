package com.gij072858.foodbox.feature.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gij072858.foodbox.core.data.seed.SeedImporter
import com.gij072858.foodbox.core.design.FoodBoxIcons
import com.gij072858.foodbox.core.design.FoodIcon
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

/** 启动页：Logo + 细进度条 + 数字进度。导入完成即推入主壳；失败可点重试 */
@Composable
fun SplashScreen(importer: SeedImporter, onDone: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    val raw by importer.progress.collectAsStateWithLifecycle()
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            importer.run()
            onDone()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = raw,
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "seedProgress",
    )

    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FoodIcon(FoodBoxIcons.Logo, size = 44.dp)
        Spacer(Modifier.height(28.dp))
        Box(
            Modifier
                .width(120.dp)
                .height(0.5.dp)
                .background(colors.hairline),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .background(colors.ink),
            )
        }
        Spacer(Modifier.height(10.dp))
        if (failed) {
            FoodText(
                "导入失败",
                TypeLevel.Meta,
                Modifier.springClickable { attempt++ },
                color = colors.danger,
            )
        } else {
            FoodText("${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%", TypeLevel.Meta, color = colors.inkMuted)
        }
    }
}
