package com.gij072858.foodbox.core.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.R

/** Android vectors converted from official Lucide 1.81.0 SVGs. */
object FoodBoxIcons {
    val Logo = R.drawable.lucide_shopping_bag
    val Pantry = R.drawable.lucide_package
    val Recipe = R.drawable.lucide_book_open
    val Sichu = R.drawable.lucide_sparkles
    val Schedule = R.drawable.lucide_timer
    val Feed = R.drawable.lucide_calendar_days
    val Profile = R.drawable.lucide_user_round
    val Settings = R.drawable.lucide_settings
    val SlidersHorizontal = R.drawable.lucide_sliders_horizontal
    val Search = R.drawable.lucide_search
    val Plus = R.drawable.lucide_plus
    val Back = R.drawable.lucide_arrow_left
    val Chevron = R.drawable.lucide_chevron_right
    val ChevronDown = R.drawable.lucide_chevron_down
    val Clock = R.drawable.lucide_clock
    val Spark = R.drawable.lucide_sparkle
    val Check = R.drawable.lucide_check
    val Help = R.drawable.lucide_circle_question_mark
    val Play = R.drawable.lucide_play
    val Pause = R.drawable.lucide_pause
    val Prev = R.drawable.lucide_skip_back
    val Next = R.drawable.lucide_skip_forward
    val Edit = R.drawable.lucide_pencil
    val Trash = R.drawable.lucide_trash
    val Calendar = R.drawable.lucide_calendar_days
    val Chart = R.drawable.lucide_chart_no_axes_column
    val Flame = R.drawable.lucide_flame
    val Leaf = R.drawable.lucide_leaf
    val Bowl = R.drawable.lucide_soup
    val Key = R.drawable.lucide_key_round
    val Star = R.drawable.lucide_star
    val Close = R.drawable.lucide_x
    val Info = R.drawable.lucide_info
    val Download = R.drawable.lucide_download
    val Upload = R.drawable.lucide_upload
    val Fullscreen = R.drawable.lucide_maximize
    val FullscreenExit = R.drawable.lucide_minimize
    val Fish = R.drawable.lucide_fish
    val Egg = R.drawable.lucide_egg
    val Checklist = R.drawable.lucide_list_checks
    val Cart = R.drawable.lucide_shopping_cart
    val Layers = R.drawable.lucide_layers
    val External = R.drawable.lucide_external_link
    val Grid = R.drawable.lucide_layout_grid
    val Lock = R.drawable.lucide_lock_keyhole
    val Unlock = R.drawable.lucide_lock_keyhole_open
    val Refresh = R.drawable.lucide_refresh_cw
    val Queue = R.drawable.lucide_list_plus
    val Minus = R.drawable.lucide_minus
}

@Composable
fun FoodIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = Color.Unspecified,
) {
    val color = if (tint == Color.Unspecified) LocalFoodBoxColors.current.ink else tint
    Image(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(color),
    )
}

@Composable
fun NavIcon(@DrawableRes icon: Int, selected: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val colors = LocalFoodBoxColors.current
    val tint by animateColorAsState(
        targetValue = if (selected) colors.ink else colors.inkMuted,
        animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
        label = "navIconTint",
    )
    FoodIcon(icon = icon, modifier = modifier, size = size, tint = tint)
}
