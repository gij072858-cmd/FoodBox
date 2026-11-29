package com.gij072858.foodbox.core.design

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayTextTest {

    @Test
    fun seedAuthorsLoseEmoji() {
        assertEquals("小柴吃不饱", "小柴吃不饱🧀".forDisplay())
        assertEquals("猪咩咩", "猪咩咩🐑".forDisplay())
    }

    @Test
    fun sequencesAndSelectorsRemoved() {
        // 家庭 ZWJ 序列、心形加变体选择符、键帽
        assertEquals("a b", "a 👨‍👩‍👧 b".forDisplay())
        assertEquals("ok", "ok❤️".forDisplay())
        assertEquals("1", "1️⃣".forDisplay())
    }

    @Test
    fun plainTextUntouched() {
        assertEquals("番茄炒蛋 15 分钟", "番茄炒蛋 15 分钟".forDisplay())
        assertEquals("", "".forDisplay())
    }
}
