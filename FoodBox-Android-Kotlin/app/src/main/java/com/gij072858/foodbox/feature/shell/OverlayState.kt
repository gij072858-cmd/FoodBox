package com.gij072858.foodbox.feature.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.FoodText
import com.gij072858.foodbox.core.design.LocalFoodBoxColors
import com.gij072858.foodbox.core.design.TypeLevel
import com.gij072858.foodbox.core.design.springClickable
import androidx.compose.runtime.LaunchedEffect
import com.gij072858.foodbox.feature.recipes.video.FullscreenVideo
import com.gij072858.foodbox.feature.recipes.video.InlineVideoController

@Immutable
data class ConfirmRequest(
    val title: String,
    val confirm: String,
    val danger: Boolean,
    val body: String = "",
    val onConfirm: () -> Unit,
)

/**
 * 壳级弹层：Sheet、确认弹窗、视频全屏层。
 * 它们画在内容录制层之外，页面只发请求，不各自持有弹层。
 */
@Stable
class OverlayState {
    var sheet by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)
        private set
    var confirm by mutableStateOf<ConfirmRequest?>(null)
        private set

    /** 正在全屏的内嵌播放器；与详情页小窗是同一个实例 */
    var fullscreen by mutableStateOf<InlineVideoController?>(null)
        private set

    fun showSheet(content: @Composable ColumnScope.() -> Unit) {
        sheet = content
    }

    fun hideSheet() {
        sheet = null
    }

    fun ask(request: ConfirmRequest) {
        sheet = null
        confirm = request
    }

    fun dismissConfirm() {
        confirm = null
    }

    fun enterFullscreen(c: InlineVideoController) {
        sheet = null
        c.fullscreen = true
        fullscreen = c
    }

    fun exitFullscreen() {
        fullscreen?.fullscreen = false
        fullscreen = null
    }
}

val LocalOverlay = staticCompositionLocalOf { OverlayState() }

/** 退场动画期间仍显示最后一次的内容 */
private class Holder<T>(var value: T)

@Composable
fun OverlayHosts(state: OverlayState) {
    val lastSheet = remember { Holder<(@Composable ColumnScope.() -> Unit)?>(null) }
    state.sheet?.let { lastSheet.value = it }
    GlassSheet(visible = state.sheet != null, onDismiss = state::hideSheet) {
        lastSheet.value?.invoke(this)
    }

    val lastConfirm = remember { Holder<ConfirmRequest?>(null) }
    state.confirm?.let { lastConfirm.value = it }
    GlassDialog(visible = state.confirm != null, onDismiss = state::dismissConfirm) {
        val req = lastConfirm.value ?: return@GlassDialog
        val colors = LocalFoodBoxColors.current
        FoodText(req.title, TypeLevel.Title)
        if (req.body.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FoodText(req.body, TypeLevel.Body, color = colors.inkMuted)
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth()) {
            ConfirmButton("取消", Modifier.weight(1f)) { state.dismissConfirm() }
            ConfirmButton(req.confirm, Modifier.weight(1f), danger = req.danger) {
                state.dismissConfirm()
                req.onConfirm()
            }
        }
    }

    // 小窗被关闭或播放器已释放时一并退出全屏
    val fs = state.fullscreen
    if (fs != null) {
        if (fs.player == null) {
            LaunchedEffect(fs) { state.exitFullscreen() }
        } else {
            FullscreenVideo(fs, onExit = state::exitFullscreen)
        }
    }
}

@Composable
private fun ConfirmButton(label: String, modifier: Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val colors = LocalFoodBoxColors.current
    Box(
        modifier
            .height(48.dp)
            .springClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        FoodText(label, TypeLevel.Body, color = if (danger) colors.danger else colors.ink)
    }
}
