package com.gij072858.foodbox.feature.m3

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.gij072858.foodbox.core.data.PrivatePhotos
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.review.*
import com.gij072858.foodbox.feature.pantry.SwipeRow
import java.io.File
import java.time.LocalDate

@Composable fun ProfileContent(data: M3Data, open: (String) -> Unit) {
    val p = data.profile
    // 头像与昵称整块可点，进入编辑资料
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "编辑资料" }
            .springClickable(shape = RoundedCornerShape(16.dp)) { open("profile/edit") },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(p.avatarPath, Modifier.size(64.dp)); Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            FoodText(p.nickname, TypeLevel.Headline, maxLines = 1)
            FoodText("Lv.${1 + p.xp.coerceAtLeast(0) / 100}", TypeLevel.Meta, color = LocalFoodBoxColors.current.inkMuted)
            Spacer(Modifier.height(8.dp)); ProgressLine(p.xp.coerceAtLeast(0) % 100 / 100f)
        }
    }
    Spacer(Modifier.height(28.dp))
    Row(Modifier.fillMaxWidth()) {
        Metric("开饭", ReviewService.countByDay(data.records).size.toString(), Modifier.weight(1f), center = true)
        Metric("连续", ReviewService.streak(data.records).toString(), Modifier.weight(1f), center = true)
        Metric("做过", data.records.map { it.recipeId }.distinct().size.toString(), Modifier.weight(1f), center = true)
        Metric("收藏", p.favoriteRecipes.size.toString(), Modifier.weight(1f), center = true)
    }
    Spacer(Modifier.height(24.dp))
    GlassSection(title = "我的厨房") {
        val rows = listOf("收藏" to "shelf/favorite", "做过的菜" to "cooked", "身体档案" to "body", "同桌成员" to "members")
        rows.forEachIndexed { i, (label, page) ->
            if (i > 0) HairlineDivider()
            ActionRow(label) { open(page) }
        }
    }
}
@Composable private fun Avatar(path: String, modifier: Modifier, loading: Boolean = false) {
    val c = LocalFoodBoxColors.current
    Box(modifier.clip(CircleShape).background(c.hairline),contentAlignment = Alignment.Center) {
        if (loading) Spinner()
        else if(path.isNotBlank() && File(path).isFile) AsyncImage(File(path),null,Modifier.fillMaxSize(),contentScale = ContentScale.Crop)
        else FoodIcon(FoodBoxIcons.Profile,size = 28.dp)
    }
}
@Composable fun ProfileEditScreen(vm: M3ViewModel, data: M3Data, back: () -> Unit) {
    if(!data.ready) { SubPage("编辑资料",back) {}; return }
    var name by rememberSaveable { mutableStateOf(data.profile.nickname) }
    var avatar by rememberSaveable { mutableStateOf(data.profile.avatarPath) }
    var copying by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val trimmedName = name.trim()
    val length = trimmedName.codePointCount(0, trimmedName.length)
    val allowed = length > 0 && (length <= MaxProfileNicknameLength || trimmedName == data.profile.nickname.trim())
    val colors = LocalFoodBoxColors.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            copying = true
            vm.action {
                try {
                    avatar = PrivatePhotos.copy(vm.app, uri, true)
                } finally {
                    copying = false
                }
            }
        }
    }
    SubPage("编辑资料", back, bottomExtra = 112.dp, overlay = {
        BottomFloat {
            GlassButton("保存", {
                saving = true
                vm.action {
                    try {
                        vm.app.m3.saveIdentity(trimmedName, avatar.ifBlank { null })
                        back()
                    } finally {
                        saving = false
                    }
                }
            }, enabled = allowed && !copying && !saving)
        }
    }) {
        item {
            Avatar(
                avatar,
                Modifier.size(80.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = if (copying) "正在处理头像" else "更换头像"
                    }
                    .springClickable(shape = CircleShape, enabled = !copying && !saving) {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                loading = copying,
            )
            SectionTitle("昵称") {
                FoodText("$length/$MaxProfileNicknameLength", TypeLevel.Meta,
                    color = if (length > MaxProfileNicknameLength) colors.danger else colors.inkMuted)
            }
            InputBox(name, { text ->
                val limit = maxOf(MaxProfileNicknameLength, name.codePointCount(0, name.length))
                val kept = minOf(limit, text.codePointCount(0, text.length))
                name = text.substring(0, text.offsetByCodePoints(0, kept))
            }, "昵称", Modifier.fillMaxWidth())
        }
    }
}
/** 收藏：只列已收藏的菜，搜索仅在其中筛选；左滑移除 */
@Composable fun ShelfScreen(vm: M3ViewModel, data: M3Data, back: () -> Unit, recipe: (Recipe) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    val colors = LocalFoodBoxColors.current
    val ids = data.profile.favoriteRecipes
    val rows = remember(data.recipes, ids, search) {
        data.recipes.filter { it.id in ids && it.name.contains(search, ignoreCase = true) }
    }
    SubPage("收藏", back, subtitle = "${ids.size} 道菜") {
        item { Spacer(Modifier.height(16.dp)); SearchCapsule(search, { search = it }, "搜索收藏"); Spacer(Modifier.height(12.dp)) }
        items(rows, key = { it.id }) { r ->
            SwipeRow("移除", { vm.action { vm.app.m3.toggleShelf(false, r.id, false) } }) {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).springClickable { recipe(r) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        FoodText(r.name, TypeLevel.Title, maxLines = 1)
                        FoodText("${r.mainCategory} · ${r.durationText}", TypeLevel.Meta, color = colors.inkMuted, maxLines = 1)
                    }
                    FoodIcon(FoodBoxIcons.Star, size = 16.dp, tint = colors.star)
                }
            }; HairlineDivider()
        }
        if (rows.isEmpty()) item {
            Spacer(Modifier.height(24.dp))
            FoodText(if (ids.isEmpty()) "还没有收藏，在菜式详情点星标即可收藏" else "没有匹配的菜式", TypeLevel.Meta, color = colors.inkMuted)
        }
    }
}
@Composable fun CookedScreen(data: M3Data, back: () -> Unit, recipe: (Recipe) -> Unit) {
    var segment by rememberSaveable { mutableIntStateOf(0) }
    var range by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    val cutoff = when(range) { 1 -> LocalDate.now().minusDays(6); 2 -> LocalDate.now().minusDays(29); else -> LocalDate.MIN }
    val records = data.records.filter { !ReviewService.date(it).isBefore(cutoff) }
    val recipes = data.recipes.associateBy { it.id }
    val rows = records.groupingBy { it.recipeId }.eachCount().entries.filter { recipes[it.key]?.name.orEmpty().contains(query,true) }.sortedByDescending { it.value }
    SubPage("做过的菜",back) {
        item {
            TextTabs(listOf("列表","统计"),segment,{ segment = it })
            ChoiceRow("时间",listOf("全部","7 天","30 天"),range,{ range = it })
            SearchCapsule(query,{ query = it },"搜索做过的菜")
            SectionTitle(if(segment == 0) "${rows.size} 道菜" else "${records.size} 次开饭记录")
        }
        items(rows,key = { it.key }) { (id,count) ->
            val r = recipes[id]
            if(segment == 0) {
                Row(Modifier.fillMaxWidth().springClickable { if(r != null) recipe(r) }.padding(vertical = 18.dp)) {
                    FoodText(r?.name ?: "已删除的菜式",TypeLevel.Title,Modifier.weight(1f)); FoodText("$count 次",TypeLevel.Meta)
                }; HairlineDivider()
            } else RankLine(r?.name ?: "已删除的菜式","$count 次",count.toFloat()/(rows.firstOrNull()?.value ?: 1))
        }
    }
}
