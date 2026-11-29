package com.gij072858.foodbox.core.service.video

import org.junit.Assert.assertEquals
import org.junit.Test

// 用例照搬 FoodBox-Go internal/videoproxy/videoproxy_test.go 的 TestWBISignature
class BiliWbiTest {

    @Test
    fun mixinKeyMatchesReference() {
        assertEquals(TEST_MIXIN, BiliWbi.mixinKey(TEST_IMG_KEY, TEST_SUB_KEY))
    }

    @Test
    fun signParamsMatchesGoExactly() {
        val params = mapOf("foo" to "114", "bar" to "514", "zab" to "1919810")
        val got = BiliWbi.signParams(params, TEST_MIXIN, 1702204169)
        assertEquals("bar=514&foo=114&wts=1702204169&zab=1919810&w_rid=8f6f2b5b3d485fe1886cec6a0be8c5d4", got)
    }

    @Test
    fun signFiltersCharsAndEncodesSpaceAsPercent20() {
        val got = BiliWbi.signParams(mapOf("k" to "a b!'()*c", "wts" to "999", "w_rid" to "x"), TEST_MIXIN, 1)
        val query = got.substringBefore("&w_rid=")
        assertEquals("k=a%20bc&wts=1", query)
        assertEquals(BiliWbi.md5Hex(query + TEST_MIXIN), got.substringAfter("&w_rid="))
    }

    @Test
    fun queryEscapeMatchesGo() {
        assertEquals("a+b%E7%95%AA-_.~%2F", BiliWbi.queryEscape("a b番-_.~/"))
    }

    @Test
    fun keyFromUrl() {
        assertEquals(TEST_IMG_KEY, BiliWbi.keyFromUrl("https://i0.hdslb.com/bfs/wbi/$TEST_IMG_KEY.png"))
    }

    @Test
    fun unsignedFallbackWhenNoKeys() {
        assertEquals("a=1&b=2", BiliWbi.signedQuery(mapOf("b" to "2", "a" to "1"), WbiCreds(), 1))
    }

    companion object {
        const val TEST_IMG_KEY = "7cd084941338484aae1ad9425b84077c"
        const val TEST_SUB_KEY = "4932caff0ff746eab6f01bf08b70ac45"
        const val TEST_MIXIN = "ea1db124af3c7062474693fa704f4ff8"
    }
}
