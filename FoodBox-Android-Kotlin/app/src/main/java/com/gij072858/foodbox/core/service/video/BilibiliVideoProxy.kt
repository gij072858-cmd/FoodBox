package com.gij072858.foodbox.core.service.video

import com.gij072858.foodbox.core.data.FoodBoxJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.io.IOException
import java.net.URI

// 对照 FoodBox-Go internal/videoproxy/videoproxy.go 与 wbi.go
// 只解析直链与请求头，播放交给 Media3；接口与 iawia002/lux 的 bilibili 提取器一致

/** 测试可指向假服务器 */
data class BiliEndpoints(
    val view: String = "https://api.bilibili.com/x/web-interface/view",
    val playUrl: String = "https://api.bilibili.com/x/player/wbi/playurl",
    val nav: String = "https://api.bilibili.com/x/web-interface/nav",
    val spi: String = "https://api.bilibili.com/x/frontend/finger/spi",
)

class BilibiliVideoProxy(
    private val http: BiliHttp,
    /** 登录 cookie；空串时站点只给游客画质 */
    private val sessdata: suspend () -> String = { "" },
    private val endpoints: BiliEndpoints = BiliEndpoints(),
    private val attempts: Int = 3,
    private val retryDelayMs: Long = 300,
    /** Unix 毫秒，测试钩子 */
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val shortPattern: Regex = SHORT_PATTERN,
) {

    private val wbiMutex = Mutex()
    private var wbiCached = WbiCreds()
    private var wbiCachedAt = 0L
    private var wbiCachedOk = false

    /** 能否解析出直链；小红书等没有 playurl 的站点为 false */
    fun supported(pageUrl: String): Boolean = bvidOf(pageUrl) != null || shortPattern.containsMatchIn(pageUrl)

    fun platform(pageUrl: String): String = if (supported(pageUrl)) "哔哩哔哩" else ""

    suspend fun resolve(pageUrl: String): BiliStream {
        val sess = sessdata()
        bvidOf(pageUrl)?.let { return resolveBilibili(it, pageOf(pageUrl), sess) }
        if (shortPattern.containsMatchIn(pageUrl)) {
            shortBvid(pageUrl)?.let { (bvid, page) -> return resolveBilibili(bvid, page, sess) }
        }
        throw UnsupportedVideoException()
    }

    /** 逐跳跟随短链，从落地地址或落地页里读 bvid；相对 Location 按应答地址解析 */
    private suspend fun shortBvid(pageUrl: String): Pair<String, Int>? {
        var next = pageUrl
        repeat(5) {
            bvidOf(next)?.let { return it to pageOf(next) }
            val resp = try {
                http.get(next, mapOf("Referer" to REFERER, "User-Agent" to USER_AGENT), followRedirects = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null
            }
            val loc = resp.location
            if (!loc.isNullOrEmpty()) {
                next = runCatching { URI(next).resolve(loc).toString() }.getOrNull() ?: return null
                return@repeat
            }
            bvidOf(resp.body.take(SHORT_BODY_LIMIT))?.let { return it to pageOf(next) }
            return null
        }
        return null
    }

    private suspend fun resolveBilibili(bvid: String, page: Int, sess: String): BiliStream {
        val creds = fetchWbi(sess)
        val referer = "$REFERER/video/$bvid"
        val view = get(endpoints.view + "?bvid=" + BiliWbi.queryEscape(bvid), sess, referer, creds, null)
        val viewData = view.obj("data")

        // ?p=N 选分 P；顶层 cid 是第 1 P，越界回落第 1 P
        val pages = viewData?.arr("pages").orEmpty()
        var cid = viewData?.long("cid") ?: 0L
        if (page > 0 && page <= pages.size) cid = (pages[page - 1] as? JsonObject)?.long("cid") ?: 0L
        if (cid == 0L && pages.isNotEmpty()) cid = (pages[0] as? JsonObject)?.long("cid") ?: 0L
        if (cid == 0L) throw BiliException("看不出这一页要播哪一段（${biliMessage(view.str("message"))}）")

        var stream = BiliStream(
            title = viewData?.str("title").orEmpty(),
            durationMs = (viewData?.long("duration") ?: 0L) * 1000,
            headers = mapOf("Referer" to REFERER, "User-Agent" to USER_AGENT, "Origin" to REFERER),
        )

        // fnval=16 要 DASH；qn=127 取账号可用的最高画质，fourk=1 放行 4K
        val dashParams = linkedMapOf(
            "bvid" to bvid, "cid" to cid.toString(), "qn" to "127",
            "fnval" to "16", "fnver" to "0", "fourk" to "1", "otype" to "json",
        )
        var play = getSigned(endpoints.playUrl, dashParams, sess, bvid)
        var filled = streamFromPlay(play, stream)
        if (filled == null) {
            // 有的视频请求 DASH 却不给 dash 对象，退回单文件再放弃
            val legacyParams = linkedMapOf(
                "bvid" to bvid, "cid" to cid.toString(), "qn" to "64",
                "fnval" to "0", "fnver" to "0", "fourk" to "0", "otype" to "json",
            )
            val legacy = getSigned(endpoints.playUrl, legacyParams, sess, bvid)
            filled = streamFromPlay(legacy, stream) ?: throw BiliException("站点没有给出可播的流")
            play = legacy
        }
        stream = filled
        if (stream.videoUrl.isEmpty()) throw BiliException("站点给出的流地址是空的")
        val timelength = play.obj("data")?.long("timelength") ?: 0L
        if (timelength > 0) stream = stream.copy(durationMs = timelength)
        return stream
    }

    /** 带缓存的 WBI key 与 buvid；失败不致命，调用方仍尝试无签名请求 */
    internal suspend fun fetchWbi(sess: String): WbiCreds {
        wbiMutex.withLock {
            if (wbiCachedOk && nowMs() - wbiCachedAt < WBI_TTL_MS) return wbiCached
        }
        var mixin = ""
        var b3 = ""
        var b4 = ""
        // 未登录时 nav 回 -101，但 key 照样给
        runCatchingNonCancel { get(endpoints.nav, sess, REFERER, WbiCreds(), allowAll) }?.let { nav ->
            val img = nav.obj("data")?.obj("wbi_img")
            val imgKey = BiliWbi.keyFromUrl(img?.str("img_url").orEmpty())
            val subKey = BiliWbi.keyFromUrl(img?.str("sub_url").orEmpty())
            if (imgKey.isNotEmpty() && subKey.isNotEmpty()) mixin = BiliWbi.mixinKey(imgKey, subKey)
        }
        runCatchingNonCancel { get(endpoints.spi, sess, REFERER, WbiCreds(), allowAll) }?.let { spi ->
            val data = spi.obj("data")
            b3 = data?.str("b_3").orEmpty().trim()
            b4 = data?.str("b_4").orEmpty().trim()
        }
        val c = WbiCreds(mixin, b3, b4)
        if (c.mixin.isNotEmpty() || c.buvid3.isNotEmpty()) {
            wbiMutex.withLock {
                wbiCached = c
                wbiCachedAt = nowMs()
                wbiCachedOk = true
            }
        }
        return c
    }

    internal suspend fun resetWbiCache() {
        wbiMutex.withLock {
            wbiCached = WbiCreds()
            wbiCachedAt = 0L
            wbiCachedOk = false
        }
    }

    /** 无签名接口（view / nav / spi），重试临时失败；allowed 放行指定的站点错误码 */
    private suspend fun get(
        endpoint: String,
        sess: String,
        referer: String,
        creds: WbiCreds,
        allowed: ((Int) -> Boolean)?,
    ): JsonObject {
        var last: Exception? = null
        for (attempt in 1..attempts) {
            try {
                return getOnce(endpoint, sess, referer, creds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is BiliApiException && allowed != null && allowed(e.code) && e.root != null) return e.root
                last = e
                if (!retryable(e) || attempt >= attempts) break
                delay(attempt * retryDelayMs)
            }
        }
        throw last ?: BiliException("站点没有回答")
    }

    /** 用缓存的 key 签名后请求并重试；风控码清掉 key 缓存，下一次用新 key */
    private suspend fun getSigned(endpoint: String, params: Map<String, String>, sess: String, bvid: String): JsonObject {
        val referer = if (bvid.isNotEmpty()) "$REFERER/video/$bvid" else REFERER
        var last: Exception? = null
        for (attempt in 1..attempts) {
            val creds = fetchWbi(sess)
            val q = BiliWbi.signedQuery(params, creds, nowMs() / 1000)
            try {
                return getOnce("$endpoint?$q", sess, referer, creds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is BiliApiException && wbiRiskCode(e.code)) resetWbiCache()
                last = e
                if (!retryable(e) || attempt >= attempts) break
                delay(attempt * retryDelayMs)
            }
        }
        throw last ?: BiliException("站点没有回答")
    }

    /** 一次请求；JSON 的 code 非 0 视为拒绝，不会被当成流 */
    private suspend fun getOnce(endpoint: String, sess: String, referer: String, creds: WbiCreds): JsonObject {
        val headers = linkedMapOf(
            "Referer" to referer,
            "User-Agent" to USER_AGENT,
            "Accept" to "application/json, text/plain, */*",
            "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8",
            "Origin" to REFERER,
            "Sec-Fetch-Dest" to "empty",
            "Sec-Fetch-Mode" to "cors",
            "Sec-Fetch-Site" to "same-site",
        )
        val cookies = buildList {
            if (sess.isNotEmpty()) add("SESSDATA=$sess")
            if (creds.buvid3.isNotEmpty()) add("buvid3=${creds.buvid3}")
            if (creds.buvid4.isNotEmpty()) add("buvid4=${creds.buvid4}")
        }
        if (cookies.isNotEmpty()) headers["Cookie"] = cookies.joinToString("; ")
        val resp = http.get(endpoint, headers, followRedirects = true)
        if (resp.code != 200) throw BiliHttpStatusException(resp.code)
        val root = try {
            FoodBoxJson.parseToJsonElement(resp.body) as? JsonObject
                ?: throw IllegalArgumentException("not an object")
        } catch (e: Exception) {
            throw BiliException("看不懂站点的回答：${e.message}", e)
        }
        val code = root.int("code") ?: 0
        if (code != 0) throw BiliApiException(code, root.str("message"), root)
        return root
    }

    private fun retryable(e: Exception): Boolean = when (e) {
        is BiliHttpStatusException -> e.code == 412 || e.code == 429 || e.code >= 500
        is BiliApiException -> wbiRiskCode(e.code)
        is BiliException -> false
        is IOException -> true
        else -> false
    }

    private suspend fun <T> runCatchingNonCancel(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        const val REFERER = "https://www.bilibili.com"

        /** 真实浏览器标识；编造的 UA 会先于签名失败触发风控 */
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        /** key 在站点每日轮换前就刷新 */
        const val WBI_TTL_MS = 10 * 60 * 1000L

        private const val SHORT_BODY_LIMIT = 512 shl 10

        /** 移动端复制的分享短链，跳转前不含 bvid */
        val SHORT_PATTERN = Regex("^https?://(?:b23\\.tv|bili2233\\.cn)/", RegexOption.IGNORE_CASE)

        // Go RE2 的 \b 只认 ASCII 单词字符；ICU 的 \b 认 Unicode，汉字紧贴时会漏，这里显式写边界
        private val BVID_PATTERN = Regex("(?<![0-9A-Za-z_])(BV[0-9A-Za-z]{10})(?![0-9A-Za-z_])", RegexOption.IGNORE_CASE)

        private val allowAll: (Int) -> Boolean = { true }

        /** bvid 区分大小写，原样返回 */
        fun bvidOf(pageUrl: String): String? = BVID_PATTERN.find(pageUrl)?.groupValues?.get(1)

        /** ?p= 的值；没写或非法为 0，表示第 1 P */
        fun pageOf(pageUrl: String): Int {
            val q = pageUrl.substringAfter('?', "").substringBefore('#')
            if (q.isEmpty()) return 0
            for (pair in q.split('&')) {
                val key = pair.substringBefore('=')
                if (key != "p") continue
                val p = pair.substringAfter('=', "").toIntOrNull() ?: return 0
                return if (p < 1) 0 else p
            }
            return 0
        }

        fun wbiRiskCode(code: Int): Boolean = code == -352 || code == -403 || code == -412 || code == -799

        /** 从一次 playurl 回答填流；没有可播视频时为 null */
        internal fun streamFromPlay(play: JsonObject, stream: BiliStream): BiliStream? {
            val data = play.obj("data") ?: return null
            val dash = data.obj("dash")
            val videos = dash?.arr("video").orEmpty().filterIsInstance<JsonObject>()
            if (dash != null && videos.isNotEmpty()) {
                val video = pickBest(videos)
                val videoUrls = uniqueUrls(urlList(video["baseUrl"]), urlList(video["backupUrl"]))
                if (videoUrls.isEmpty()) return null
                var out = stream.copy(
                    videoUrl = videoUrls[0],
                    videoUrls = videoUrls,
                    qndesc = qualityName(video.int("id") ?: 0, video.int("width") ?: 0),
                )
                // DASH 的视频轨没有声音，音频是第二个文件
                val audios = dash.arr("audio").orEmpty().filterIsInstance<JsonObject>()
                if (audios.isNotEmpty()) {
                    val audio = pickBest(audios)
                    val audioUrls = uniqueUrls(urlList(audio["baseUrl"]), urlList(audio["backupUrl"]))
                    if (audioUrls.isNotEmpty()) out = out.copy(audioUrl = audioUrls[0], audioUrls = audioUrls)
                }
                return out
            }
            val durl = data.arr("durl").orEmpty().filterIsInstance<JsonObject>()
            if (durl.isNotEmpty()) {
                // 旧式单文件：音画一体
                val url = durl[0].str("url")
                val out = stream.copy(
                    videoUrl = url,
                    videoUrls = listOf(url),
                    qndesc = (durl[0].int("quality") ?: 0).toString(),
                )
                return if (url.isNotEmpty()) out else null
            }
            return null
        }

        /** baseUrl 可能是单个字符串、数组或 null */
        private fun urlList(e: JsonElement?): List<String> = when (e) {
            null, JsonNull -> emptyList()
            is JsonPrimitive -> listOfNotNull(e.contentOrNull)
            is JsonArray -> e.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            else -> emptyList()
        }

        /** 主地址在前，去重保序 */
        private fun uniqueUrls(vararg lists: List<String>): List<String> {
            val seen = HashSet<String>()
            val out = ArrayList<String>()
            for (list in lists) for (u in list) {
                if (u.isEmpty() || !seen.add(u)) continue
                out += u
            }
            return out
        }

        /** 取 bandwidth 最大的一条，相同取先出现的 */
        private fun pickBest(items: List<JsonObject>): JsonObject {
            var best = items[0]
            var top = best.int("bandwidth") ?: 0
            for (i in 1 until items.size) {
                val b = items[i].int("bandwidth") ?: 0
                if (b > top) {
                    best = items[i]
                    top = b
                }
            }
            return best
        }

        internal fun qualityName(id: Int, width: Int): String = when (id) {
            127 -> "账号可用的最高"
            116 -> "高帧率 4K"
            112 -> "1080P 加高清"
            80 -> "1080P"
            74 -> "骁龙 720P"
            64 -> "720P"
            32 -> "480P"
            16 -> "720P 投屏"
            else -> if (width > 0) "$width 宽" else "默认"
        }
    }
}

private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
