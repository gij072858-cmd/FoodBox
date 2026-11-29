package com.gij072858.foodbox.core.data

import android.content.res.AssetManager
import java.io.InputStream

/** 只读内置资产入口；单测可替换 */
interface AssetSource {
    fun open(path: String): InputStream
}

class AndroidAssetSource(private val assets: AssetManager) : AssetSource {
    override fun open(path: String): InputStream = assets.open(path)
}

/** 内置图片路径，交给 Coil 3 加载 */
object AssetImages {
    private const val ROOT = "file:///android_asset/images/"

    /** manifest 里的相对路径，如 items/fan-qie.webp */
    fun uri(relative: String): String = ROOT + relative.trimStart('/')

    fun platformIcon(platform: String): String? = when (platform) {
        "douyin" -> uri("icons/icon_douyin.webp")
        "xiaohongshu" -> uri("icons/icon_xiaohongshu.webp")
        "self" -> uri("icons/icon_self.webp")
        else -> null
    }
}
