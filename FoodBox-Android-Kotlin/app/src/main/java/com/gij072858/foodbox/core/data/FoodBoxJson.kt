package com.gij072858.foodbox.core.data

import kotlinx.serialization.json.Json

/** 读：容忍未知键，null 回落默认值（isDish 缺省或 null 即 true） */
val FoodBoxJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
}

/** 写入 JSON 文本列：保留 null 与默认值，输出形状对齐 Go json.Marshal，备份可互通 */
val ColumnJson: Json = Json {
    encodeDefaults = true
    explicitNulls = true
}
