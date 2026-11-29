package com.gij072858.foodbox.core.design

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 锁死的 6 档字阶。业务代码禁止裸写 TextStyle 或 sp，只能用 [FoodText] + [TypeLevel]。
 * 全部系统黑体；中文黑体 400 发虚，正文起步即 Medium，层级靠字号与墨色拉开。
 */
enum class TypeLevel { Display, Headline, Title, Body, Meta, Micro }

@Immutable
class FoodBoxTypography internal constructor(
    val display: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val meta: TextStyle,
    val micro: TextStyle,
) {
    operator fun get(level: TypeLevel): TextStyle = when (level) {
        TypeLevel.Display -> display
        TypeLevel.Headline -> headline
        TypeLevel.Title -> title
        TypeLevel.Body -> body
        TypeLevel.Meta -> meta
        TypeLevel.Micro -> micro
    }

    companion object {
        val Default = FoodBoxTypography(
            // 页面大标题、问候、详情菜名
            display = TextStyle(
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.02).em,
            ),
            // 卡片标题、分区标题
            headline = TextStyle(
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.01).em,
            ),
            // 菜名、条目名
            title = TextStyle(
                fontSize = 17.sp,
                lineHeight = 24.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
            ),
            // 行标签、选项、正文
            body = TextStyle(
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
            ),
            // 摘要、辅助信息；等宽数字：时长、克数、热量、时间
            meta = TextStyle(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            // 角标
            micro = TextStyle(
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

val LocalFoodBoxType = staticCompositionLocalOf { FoodBoxTypography.Default }

/** 唯一的文本入口；颜色缺省取墨色；渲染前经 [forDisplay] 剔除 emoji，数据原文不变 */
@Composable
fun FoodText(
    text: String,
    level: TypeLevel,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    weight: FontWeight? = null,
) {
    val ink = LocalFoodBoxColors.current.ink
    val base = LocalFoodBoxType.current[level]
    val shown = remember(text) { text.forDisplay() }
    BasicText(
        text = shown,
        modifier = modifier,
        style = base.copy(
            color = if (color == Color.Unspecified) ink else color,
            textAlign = align ?: base.textAlign,
            fontWeight = weight ?: base.fontWeight,
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}
