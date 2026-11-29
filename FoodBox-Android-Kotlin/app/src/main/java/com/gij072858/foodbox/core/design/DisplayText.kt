package com.gij072858.foodbox.core.design

/**
 * 显示层文本净化：数据库保留种子原文（与桌面端备份互通），
 * 仅在渲染前剔除 emoji 及其变体选择符、连接符、键帽、区域旗与标签序列。
 */
private val EMOJI = Regex(
    "[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}" +
        "\\x{FE00}-\\x{FE0F}\\x{200D}\\x{20E3}\\x{E0020}-\\x{E007F}]"
)

private val SPACES = Regex("\\s{2,}")

fun String.forDisplay(): String = replace(EMOJI, "").replace(SPACES, " ").trim()
