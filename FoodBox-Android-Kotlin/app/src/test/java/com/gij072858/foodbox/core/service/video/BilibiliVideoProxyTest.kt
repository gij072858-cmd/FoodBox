package com.gij072858.foodbox.core.service.video

import com.gij072858.foodbox.core.service.video.BiliWbiTest.Companion.TEST_IMG_KEY
import com.gij072858.foodbox.core.service.video.BiliWbiTest.Companion.TEST_MIXIN
import com.gij072858.foodbox.core.service.video.BiliWbiTest.Companion.TEST_SUB_KEY
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

// 用例照搬 FoodBox-Go internal/videoproxy/videoproxy_test.go；外部播放器相关用例（mpv / VLC）不适用于 Media3，未移植
class BilibiliVideoProxyTest {

    private val host = "https://api.test"

    private val endpoints = BiliEndpoints(
        view = "$host/x/web-interface/view",
        playUrl = "$host/x/player/wbi/playurl",
        nav = "$host/x/web-interface/nav",
        spi = "$host/x/frontend/finger/spi",
    )

    private val navBody = """{"code":-101,"data":{"wbi_img":{
        "img_url":"https://i0.hdslb.com/bfs/wbi/$TEST_IMG_KEY.png",
        "sub_url":"https://i0.hdslb.com/bfs/wbi/$TEST_SUB_KEY.png"}}}"""

    private val spiBody = """{"code":0,"data":{"b_3":"test-buvid3","b_4":"test-buvid4"}}"""

    /** 假站点：按路径回包，记录每个路径收到的 Referer|Cookie，并校验 playurl 的签名 */
    private class FakeSite(
        private val routes: Map<String, (String) -> BiliResponse>,
        private val failures: MutableList<String>,
    ) : BiliHttp {
        val seen = LinkedHashMap<String, String>()
        val calls = ArrayList<String>()

        override suspend fun get(url: String, headers: Map<String, String>, followRedirects: Boolean): BiliResponse {
            calls += url
            val path = url.substringAfter("://").substringAfter('/').let { "/" + it.substringBefore('?') }
            seen[path] = headers["Referer"].orEmpty() + "|" + headers["Cookie"].orEmpty()
            val handler = routes[path] ?: run {
                failures += "unexpected path $path"
                return BiliResponse(404)
            }
            return handler(url)
        }
    }

    private fun checkWbi(url: String, failures: MutableList<String>) {
        val q = url.substringAfter('?')
        val i = q.lastIndexOf("&w_rid=")
        if (i < 0) {
            failures += "playurl was not WBI signed: $q"
            return
        }
        val signed = q.substring(0, i)
        val got = q.substring(i + "&w_rid=".length)
        val want = BiliWbi.md5Hex(signed + TEST_MIXIN)
        if (got != want) failures += "w_rid = $got, want $want"
        if (!signed.contains("wts=")) failures += "signed query has no wts: $signed"
    }

    private fun ok(body: String) = BiliResponse(200, body = body)

    private fun site(view: String, play: String, failures: MutableList<String>, checkDash: Boolean = true) = FakeSite(
        mapOf(
            "/x/web-interface/nav" to { _ -> ok(navBody) },
            "/x/frontend/finger/spi" to { _ -> ok(spiBody) },
            "/x/web-interface/view" to { _ -> ok(view) },
            "/x/player/wbi/playurl" to { url ->
                checkWbi(url, failures)
                if (checkDash) {
                    if (!url.contains("fnval=16")) failures += "playurl asked without fnval=16: $url"
                    if (!url.contains("qn=127")) failures += "playurl asked without the best quality: $url"
                }
                ok(play)
            },
        ),
        failures,
    )

    private fun proxy(http: BiliHttp, sess: String = "", shortPattern: Regex = BilibiliVideoProxy.SHORT_PATTERN) =
        BilibiliVideoProxy(
            http = http,
            sessdata = { sess },
            endpoints = endpoints,
            retryDelayMs = 0,
            shortPattern = shortPattern,
        )

    private fun assertNoFailures(failures: List<String>) {
        if (failures.isNotEmpty()) fail(failures.joinToString("\n"))
    }

    @Test
    fun dashSplitsPictureAndSound() = runBlocking {
        val failures = mutableListOf<String>()
        val view = """{"code":0,"data":{"title":"青椒肉丝怎么做","duration":125,"cid":4242}}"""
        val play = """{"code":0,"data":{"timelength":125000,"dash":{
            "video":[
              {"id":64,"codecid":7,"bandwidth":900000,"width":1280,"baseUrl":["https://cdn.example/v-weak.m4s"]},
              {"id":80,"codecid":12,"bandwidth":3000000,"width":1920,"baseUrl":"https://cdn.example/v-best.m4s",
               "backupUrl":["https://cdn.example/v-backup.m4s"]}],
            "audio":[{"id":30280,"bandwidth":192000,"baseUrl":["https://cdn.example/a-best.m4s"],
               "backupUrl":["https://cdn.example/a-backup.m4s"]}]}}}"""
        val http = site(view, play, failures)
        val stream = proxy(http, sess = "sess-abc").resolve(TEST_PAGE)

        assertEquals("https://cdn.example/v-best.m4s", stream.videoUrl)
        assertEquals("https://cdn.example/a-best.m4s", stream.audioUrl)
        assertEquals(listOf("https://cdn.example/v-best.m4s", "https://cdn.example/v-backup.m4s"), stream.videoUrls)
        assertEquals(listOf("https://cdn.example/a-best.m4s", "https://cdn.example/a-backup.m4s"), stream.audioUrls)
        assertEquals("青椒肉丝怎么做", stream.title)
        assertEquals(125_000L, stream.durationMs)
        assertEquals("1080P", stream.qndesc)
        assertTrue(stream.isSplit)
        assertEquals(BilibiliVideoProxy.REFERER, stream.headers["Referer"])
        assertEquals(BilibiliVideoProxy.USER_AGENT, stream.headers["User-Agent"])
        assertEquals(BilibiliVideoProxy.REFERER, stream.headers["Origin"])

        for ((path, seen) in http.seen) {
            assertTrue("$path got Referer $seen", seen.startsWith("https://www.bilibili.com"))
            assertTrue("$path got Cookie $seen", seen.contains("SESSDATA=sess-abc"))
        }
        assertTrue(http.seen["/x/player/wbi/playurl"].orEmpty().contains("buvid3=test-buvid3"))
        assertTrue(http.seen["/x/player/wbi/playurl"].orEmpty().contains("buvid4=test-buvid4"))
        assertTrue(http.seen["/x/web-interface/view"].orEmpty().startsWith("https://www.bilibili.com/video/BV1GJ411x7h7|"))
        assertNoFailures(failures)
    }

    @Test
    fun fallsBackToSingleFile() = runBlocking {
        val failures = mutableListOf<String>()
        val view = """{"code":0,"data":{"cid":7,"title":"x","duration":10}}"""
        // DASH 请求不给 dash 对象，第二次单文件请求给 durl
        val dashMiss = """{"code":0,"data":{"timelength":10000}}"""
        val single = """{"code":0,"data":{"timelength":10000,"durl":[{"url":"https://cdn.example/one.mp4","quality":80}]}}"""
        val asked = ArrayList<String>()
        val http = FakeSite(
            mapOf(
                "/x/web-interface/nav" to { _ -> ok(navBody) },
                "/x/frontend/finger/spi" to { _ -> ok(spiBody) },
                "/x/web-interface/view" to { _ -> ok(view) },
                "/x/player/wbi/playurl" to { url ->
                    checkWbi(url, failures)
                    asked += url
                    if (url.contains("fnval=16")) ok(dashMiss) else ok(single)
                },
            ),
            failures,
        )
        val stream = proxy(http).resolve(TEST_PAGE)
        assertEquals("https://cdn.example/one.mp4", stream.videoUrl)
        assertEquals("", stream.audioUrl)
        assertFalse(stream.isSplit)
        assertEquals("80", stream.qndesc)
        assertEquals(2, asked.size)
        assertTrue(asked[1].contains("qn=64") && asked[1].contains("fnval=0"))
        assertNoFailures(failures)
    }

    @Test
    fun followsShortLink() = runBlocking {
        val failures = mutableListOf<String>()
        assertTrue(proxy(site("{}", "{}", failures)).supported("https://b23.tv/abc123"))
        assertTrue(proxy(site("{}", "{}", failures)).supported("https://bili2233.cn/abc123"))

        val view = """{"code":0,"data":{"cid":7,"title":"短链","duration":10}}"""
        val play = """{"code":0,"data":{"timelength":10000,"durl":[{"url":"https://cdn.example/one.mp4","quality":80}]}}"""
        val base = site(view, play, failures, checkDash = false)
        val http = BiliHttp { url, headers, follow ->
            if (url == "$host/s/abc123") {
                assertFalse("short link hop must not follow redirects itself", follow)
                BiliResponse(302, location = "/video/BV1GJ411x7h7/")
            } else {
                base.get(url, headers, follow)
            }
        }
        val stream = proxy(http, shortPattern = Regex("^https://api\\.test/s/")).resolve("$host/s/abc123")
        assertEquals("短链", stream.title)
        assertNoFailures(failures)
    }

    @Test
    fun shortLinkReadsBvidFromLandingPage() = runBlocking {
        val failures = mutableListOf<String>()
        val view = """{"code":0,"data":{"cid":7,"title":"落地页","duration":10}}"""
        val play = """{"code":0,"data":{"durl":[{"url":"https://cdn.example/one.mp4","quality":80}]}}"""
        val base = site(view, play, failures, checkDash = false)
        val http = BiliHttp { url, headers, follow ->
            if (url == "https://b23.tv/xyz") BiliResponse(200, body = "<html>【分享】BV1GJ411x7h7 哔哩哔哩</html>")
            else base.get(url, headers, follow)
        }
        assertEquals("落地页", proxy(http).resolve("https://b23.tv/xyz").title)
        assertNoFailures(failures)
    }

    @Test
    fun bvidKeepsItsCase() {
        assertEquals("BV1Uv411N7Kh", BilibiliVideoProxy.bvidOf("https://www.bilibili.com/video/BV1Uv411N7Kh"))
        assertEquals(
            "BV1GJ411x7h7",
            BilibiliVideoProxy.bvidOf("【搬运】https://www.bilibili.com/video/BV1GJ411x7h7/?p=2 分享自哔哩哔哩"),
        )
        // 汉字紧贴时 Go 的 ASCII \b 仍成立
        assertEquals("BV1GJ411x7h7", BilibiliVideoProxy.bvidOf("视频BV1GJ411x7h7好看"))
        // 多一位字符就不是 bvid
        assertNull(BilibiliVideoProxy.bvidOf("BV1GJ411x7h7a"))
        assertNull(BilibiliVideoProxy.bvidOf("https://www.bilibili.com/video/av170001"))
    }

    @Test
    fun pageParam() {
        val cases = listOf(TEST_PAGE to 0, "$TEST_PAGE?p=2" to 2, "$TEST_PAGE?p=0" to 0, "$TEST_PAGE?p=notanumber" to 0)
        for ((url, want) in cases) assertEquals(url, want, BilibiliVideoProxy.pageOf(url))
    }

    @Test
    fun pageSelectsCid() = runBlocking {
        val failures = mutableListOf<String>()
        val view = """{"code":0,"data":{"cid":1,"title":"分P","pages":[{"cid":1},{"cid":22}]}}"""
        val play = """{"code":0,"data":{"durl":[{"url":"https://cdn.example/p2.mp4","quality":80}]}}"""
        val http = site(view, play, failures)
        proxy(http).resolve("$TEST_PAGE?p=2")
        val playCall = http.calls.first { it.contains("/x/player/wbi/playurl") }
        assertTrue(playCall, playCall.contains("cid=22"))
        assertNoFailures(failures)
    }

    @Test
    fun refusesWhatItCannotKnow() = runBlocking {
        val failures = mutableListOf<String>()
        val p = proxy(site("{}", "{}", failures))
        assertFalse(p.supported("https://www.xiaohongshu.com/explore/abc123"))
        assertEquals("哔哩哔哩", p.platform(TEST_PAGE))
        assertEquals("", p.platform("https://www.xiaohongshu.com/explore/abc"))
        try {
            p.resolve("https://www.xiaohongshu.com/explore/abc")
            fail("resolved a site it does not know")
        } catch (_: UnsupportedVideoException) {
        }

        // 站点拒绝（如 -403）要带着它自己的原因回来，不能变成空流
        val view = """{"code":0,"data":{"cid":7}}"""
        val play = """{"code":-403,"message":"请求过于频繁"}"""
        val http = site(view, play, failures)
        try {
            proxy(http).resolve(TEST_PAGE)
            fail("a refusal was turned into a stream")
        } catch (e: BiliApiException) {
            assertEquals(-403, e.code)
            assertTrue(e.message.orEmpty(), e.message.orEmpty().contains("请求过于频繁"))
        }
        // 风控码可重试：三次全部被拒
        assertEquals(3, http.calls.count { it.contains("/x/player/wbi/playurl") })
        assertNoFailures(failures)
    }

    @Test
    fun retriesTransientStatusThenSucceeds() = runBlocking {
        val failures = mutableListOf<String>()
        var viewHits = 0
        val view = """{"code":0,"data":{"cid":7,"title":"重试"}}"""
        val play = """{"code":0,"data":{"durl":[{"url":"https://cdn.example/one.mp4","quality":80}]}}"""
        val base = site(view, play, failures)
        val http = BiliHttp { url, headers, follow ->
            if (url.contains("/x/web-interface/view") && viewHits++ < 2) BiliResponse(503)
            else base.get(url, headers, follow)
        }
        assertEquals("重试", proxy(http).resolve(TEST_PAGE).title)
        assertEquals(3, viewHits)
        assertNoFailures(failures)
    }

    @Test
    fun permanentStatusIsNotRetried() = runBlocking {
        var viewHits = 0
        val failures = mutableListOf<String>()
        val base = site("{}", "{}", failures)
        val http = BiliHttp { url, headers, follow ->
            if (url.contains("/x/web-interface/view")) {
                viewHits++
                BiliResponse(404)
            } else {
                base.get(url, headers, follow)
            }
        }
        try {
            proxy(http).resolve(TEST_PAGE)
            fail("404 should fail")
        } catch (e: BiliHttpStatusException) {
            assertEquals(404, e.code)
        }
        assertEquals(1, viewHits)
    }

    @Test
    fun wbiKeysAreCachedForTenMinutes() = runBlocking {
        val failures = mutableListOf<String>()
        val view = """{"code":0,"data":{"cid":7}}"""
        val play = """{"code":0,"data":{"durl":[{"url":"https://cdn.example/one.mp4"}]}}"""
        val http = site(view, play, failures)
        var now = 1_000_000L
        val p = BilibiliVideoProxy(http, endpoints = endpoints, retryDelayMs = 0, nowMs = { now })
        p.resolve(TEST_PAGE)
        p.resolve(TEST_PAGE)
        assertEquals(1, http.calls.count { it.contains("/nav") })
        now += BilibiliVideoProxy.WBI_TTL_MS
        p.resolve(TEST_PAGE)
        assertEquals(2, http.calls.count { it.contains("/nav") })
        assertNoFailures(failures)
    }

    private companion object {
        const val TEST_PAGE = "https://www.bilibili.com/video/BV1GJ411x7h7/"
    }
}
