package com.gij072858.foodbox.feature.shell

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.core.design.FoodBoxIcons
import kotlinx.serialization.Serializable

@Serializable
data object SplashRoute

@Serializable
data object MainRoute

/** 二级聚合空间；kind 为 [SecondaryKind] 名 */
@Serializable
data class AggregateRoute(val kind: String)

@Serializable
data class M3Route(val page: String, val argument: String = "")

/** 菜式详情；name、tone（DishTone 名）与列表照片随路由带入，共享元素首帧即可对齐 */
@Serializable
data class RecipeRoute(val id: Long, val name: String, val tone: String = "", val image: String = "")

/** 新建 / 编辑菜式；id 为 0 表示新建 */
@Serializable
data class RecipeEditRoute(val id: Long = 0)

/** 食材详情；名称和图片与仓库行共用，库存数据按 id 读取。 */
@Serializable
data class PantryItemRoute(val id: Long, val name: String, val image: String = "", val fromCatalog: Boolean = false)

@Serializable
data object PantryCatalogRoute

@Serializable
data object PantryStarterRoute

@Serializable
data object PantryShoppingRoute

@Serializable
data object SchedulePrepRoute

@Serializable
data object ScheduleRunRoute


/** M0 验收台，移到「设置 › 调试」 */
@Serializable
data object ProbeRoute

enum class MainTab(val icon: Int, val label: String) {
    Pantry(FoodBoxIcons.Pantry, "仓库"),
    Recipe(FoodBoxIcons.Recipe, "菜式"),
    Sichu(FoodBoxIcons.Sichu, "私厨"),
    Schedule(FoodBoxIcons.Schedule, "掌序");

    companion object {
        private val all = entries.toList()
        private val withoutPantry = listOf(Recipe, Sichu, Schedule)

        fun visible(pantryOff: Boolean): List<MainTab> = if (pantryOff) withoutPantry else all
    }
}

enum class SecondaryKind(val icon: Int, val label: String) {
    Journal(FoodBoxIcons.Feed, "食历"),
    Nutrition(FoodBoxIcons.Chart, "营养"),
    Me(FoodBoxIcons.Profile, "我的"),
    Settings(FoodBoxIcons.Settings, "设置");

    companion object {
        fun of(name: String): SecondaryKind = entries.firstOrNull { it.name == name } ?: Journal
    }
}

/** 共享元素所需的两个作用域 */
@OptIn(ExperimentalSharedTransitionApi::class)
class SharedScopes(
    val transition: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
)

internal enum class DetailThumbnail(val size: Dp, val corner: Dp) {
    Recipe(56.dp, 14.dp),
    Pantry(56.dp, 16.dp),
    Catalog(44.dp, 12.dp),
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedThumb(scopes: SharedScopes, key: Any, thumbnail: DetailThumbnail? = null): Modifier = with(scopes.transition) {
    val contentState = rememberSharedContentState(key)
    val transform = remember { BoundsTransform { _, _ -> spring(dampingRatio = 0.86f, stiffness = 380f) } }
    if (thumbnail == null) {
        return@with this@sharedThumb.sharedElement(
            contentState, animatedVisibilityScope = scopes.visibility, boundsTransform = transform,
        )
    }
    val windowWidth = LocalWindowInfo.current.containerSize.width
    val overlayClip = remember(this, thumbnail, windowWidth) {
        OverlayClip(object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                val thumbWidth = with(density) { thumbnail.size.toPx() }
                // 使用实际的过渡宽度插值，让圆角与缩放同帧落到缩略图。
                val fraction = ((size.width - thumbWidth) / (windowWidth - thumbWidth).coerceAtLeast(1f)).coerceIn(0f, 1f)
                return RoundedCornerShape(thumbnail.corner * (1f - fraction)).createOutline(size, layoutDirection, density)
            }
        })
    }
    this@sharedThumb.sharedElement(
        contentState,
        animatedVisibilityScope = scopes.visibility,
        boundsTransform = transform,
        clipInOverlayDuringTransition = overlayClip,
    )
}

/**
 * 菜名在列表与详情之间共享边界：列表 Title 推入为详情 Display。
 * 按边界整体缩放文字而不是每帧按新宽度重排，往返都不卡顿。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedName(scopes: SharedScopes, key: Any): Modifier = with(scopes.transition) {
    this@sharedName.sharedBounds(
        sharedContentState = rememberSharedContentState(key),
        animatedVisibilityScope = scopes.visibility,
        resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.scaleToBounds(
            androidx.compose.ui.layout.ContentScale.FillWidth,
            androidx.compose.ui.Alignment.CenterStart,
        ),
        boundsTransform = BoundsTransform { _, _ -> spring(dampingRatio = 0.86f, stiffness = 380f) },
    )
}

fun nameKey(id: Long): String = "name-$id"

/** 类别标在列表与详情之间共享 */
fun markKey(id: Long): String = "mark-$id"
