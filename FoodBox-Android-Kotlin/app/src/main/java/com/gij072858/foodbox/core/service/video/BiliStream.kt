package com.gij072858.foodbox.core.service.video

// 对照 FoodBox-Go internal/videoproxy/videoproxy.go 的 Stream 与错误类型

/**
 * 一路可播的流：视频轨、站点拆开时的音频轨（B 站 DASH 一定拆），以及 CDN 要求的请求头。
 * videoUrls / audioUrls 主地址在前，其余为备用 CDN。
 */
data class BiliStream(
    val videoUrl: String = "",
    val audioUrl: String = "",
    val videoUrls: List<String> = emptyList(),
    val audioUrls: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val durationMs: Long = 0,
    val title: String = "",
    /** 站点对该画质的叫法，如 "1080P" */
    val qndesc: String = "",
) {
    val referrer: String get() = headers["Referer"].orEmpty()

    /** 单文件流（durl）音画一体，只需一个源 */
    val isSplit: Boolean get() = audioUrl.isNotEmpty()
}

/** 解析失败；message 为可直接展示的中文原因 */
open class BiliException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** 非 200 回答，重试据此区分临时 5xx 与永久 404 */
class BiliHttpStatusException(val code: Int) : BiliException("站点返回了 $code")

/** 站点自己的 {"code":..., "message":...} 拒绝；root 为完整回答，nav 的 -101 仍要读里面的 key */
class BiliApiException(
    val code: Int,
    val apiMessage: String,
    internal val root: kotlinx.serialization.json.JsonObject? = null,
) : BiliException("站点拒绝了请求（${biliMessage(apiMessage)}）")

/** 不支持直链解析的站点（小红书等），调用方改走浏览器 */
class UnsupportedVideoException : BiliException("这个站点的视频只能在应用内网页里播放")

internal fun biliMessage(m: String): String = m.ifEmpty { "未知原因" }
