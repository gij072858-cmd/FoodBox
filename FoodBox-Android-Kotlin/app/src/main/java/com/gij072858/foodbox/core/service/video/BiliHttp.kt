package com.gij072858.foodbox.core.service.video

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 一次 GET 的结果；location 只在不跟随跳转时有值 */
data class BiliResponse(
    val code: Int,
    val location: String? = null,
    val body: String = "",
)

/** 网络失败抛 IOException；单测换成假实现 */
fun interface BiliHttp {
    suspend fun get(url: String, headers: Map<String, String>, followRedirects: Boolean): BiliResponse
}

/** 超时与 Go 一致：接口 20s，短链 10s */
class OkHttpBiliHttp(base: OkHttpClient = OkHttpClient()) : BiliHttp {

    private val api = base.newBuilder().callTimeout(20, TimeUnit.SECONDS).build()

    private val hop = base.newBuilder()
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun get(url: String, headers: Map<String, String>, followRedirects: Boolean): BiliResponse {
        val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        val call = (if (followRedirects) api else hop).newCall(req)
        return suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching {
                        response.use {
                            BiliResponse(it.code, it.header("Location"), readLimited(it))
                        }
                    }
                    result.fold(
                        onSuccess = { if (cont.isActive) cont.resume(it) },
                        onFailure = { if (cont.isActive) cont.resumeWithException(it) },
                    )
                }
            })
        }
    }

    /** 与 Go io.LimitReader 4MB 一致 */
    private fun readLimited(resp: Response): String {
        val body = resp.body ?: return ""
        val source = body.source()
        source.request(LIMIT)
        val n = minOf(source.buffer.size, LIMIT)
        return source.buffer.readUtf8(n)
    }

    private companion object {
        const val LIMIT = 4L shl 20
    }
}
