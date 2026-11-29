package com.gij072858.foodbox.core.service.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AppUpdaterTest {
    @Test
    fun onlyOffersAnApkWithAHigherVersionCode() {
        val release = releaseWithAssets(
            asset("foodbox-android-2.apk"),
            asset("foodbox-android-3.apk"),
            asset("foodbox-debug.apk"),
        )

        val update = requireNotNull(AppUpdater.findUpdate(release, currentCode = 2))
        assertEquals(3, update.versionCode)
        assertEquals("0.3.0", update.version)
        assertEquals(
            "https://github.com/azurenigmas/FoodBox/releases/download/v0.3.0/foodbox-android-3.apk",
            update.url,
        )
        assertNull(AppUpdater.findUpdate(release, currentCode = 3))
    }

    @Test
    fun rejectsAnUpdateWithoutAUsableDigest() {
        val release = releaseWithAssets(asset("foodbox-android-3.apk", digest = ""))

        assertThrows(IllegalStateException::class.java) {
            AppUpdater.findUpdate(release, currentCode = 2)
        }
    }

    private fun releaseWithAssets(vararg assets: String) = Json.parseToJsonElement(
        """{"tag_name":"v0.3.0","assets":[${assets.joinToString(",")}]}""",
    ).jsonObject

    private fun asset(name: String, digest: String = "sha256:" + "a".repeat(64)) =
        """{"name":"$name","size":100,"digest":"$digest"}"""
}
