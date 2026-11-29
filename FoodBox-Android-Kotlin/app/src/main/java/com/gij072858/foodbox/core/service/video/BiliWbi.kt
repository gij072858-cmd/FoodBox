package com.gij072858.foodbox.core.service.video

import java.security.MessageDigest

// 对照 FoodBox-Go internal/videoproxy/wbi.go
// 算法见 bilibili-API-collect docs/misc/sign/wbi.md

/** WBI 密钥与匿名设备 cookie */
data class WbiCreds(
    val mixin: String = "",
    val buvid3: String = "",
    val buvid4: String = "",
)

object BiliWbi {

    /** 站点固定的置换表 */
    private val MIXIN_KEY_ENC_TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
        37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
        22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52,
    )

    /** 两把公开 key 混成 32 位密钥；按字节取，与 Go raw[i] 一致 */
    fun mixinKey(imgKey: String, subKey: String): String {
        val raw = (imgKey + subKey).toByteArray(Charsets.UTF_8)
        if (raw.isEmpty()) return ""
        val out = ByteArray(32)
        var n = 0
        for (i in MIXIN_KEY_ENC_TAB) {
            if (i >= raw.size) continue
            out[n++] = raw[i]
            if (n == 32) break
        }
        return String(out, 0, n, Charsets.ISO_8859_1)
    }

    /** wbi_img 地址的文件名去扩展名 */
    fun keyFromUrl(raw: String): String {
        var s = raw
        val slash = s.lastIndexOf('/')
        if (slash >= 0) s = s.substring(slash + 1)
        val dot = s.indexOf('.')
        if (dot >= 0) s = s.substring(0, dot)
        return s
    }

    /** 签名前去掉 !'()* */
    fun filterValue(v: String): String = v.filterNot { it == '!' || it == '\'' || it == '(' || it == ')' || it == '*' }

    /** Go url.QueryEscape：只保留 A-Z a-z 0-9 - _ . ~，空格为 +，其余逐字节 %XX */
    fun queryEscape(s: String): String {
        val bytes = s.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(bytes.size + 8)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            when {
                c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code || c in '0'.code..'9'.code ||
                    c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code -> sb.append(c.toChar())
                c == ' '.code -> sb.append('+')
                else -> {
                    sb.append('%')
                    sb.append(HEX[c shr 4])
                    sb.append(HEX[c and 0x0F])
                }
            }
        }
        return sb.toString()
    }

    private const val HEX = "0123456789ABCDEF"

    /** Go url.Values.Encode：键升序，键值都 QueryEscape */
    fun encode(params: Map<String, String>): String =
        params.keys.sorted().joinToString("&") { queryEscape(it) + "=" + queryEscape(params.getValue(it)) }

    /** 排序、编码（空格 %20）、加 wts，再拼 w_rid */
    fun signParams(params: Map<String, String>, mixin: String, nowSec: Long): String {
        val q = HashMap<String, String>(params.size + 1)
        for ((k, v) in params) {
            if (k == "w_rid" || k == "wts") continue
            q[k] = filterValue(v)
        }
        q["wts"] = nowSec.toString()
        val query = q.keys.sorted().joinToString("&") { k ->
            queryEscape(k) + "=" + queryEscape(q.getValue(k)).replace("+", "%20")
        }
        return "$query&w_rid=" + md5Hex(query + mixin)
    }

    /** 没拿到 key 时退回普通查询，让请求仍有机会成功 */
    fun signedQuery(params: Map<String, String>, creds: WbiCreds, nowSec: Long): String =
        if (creds.mixin.isEmpty()) encode(params) else signParams(params, creds.mixin, nowSec)

    fun md5Hex(s: String): String {
        val sum = MessageDigest.getInstance("MD5").digest(s.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(32)
        for (b in sum) {
            val c = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[c shr 4])
            sb.append("0123456789abcdef"[c and 0x0F])
        }
        return sb.toString()
    }
}
