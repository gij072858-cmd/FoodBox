package com.gij072858.foodbox.testing

import com.gij072858.foodbox.core.data.AssetSource
import java.io.File
import java.io.InputStream

/** 纯 JVM 单测直接读 src/main/assets，无需 Robolectric；Gradle 单测工作目录为模块目录 */
object FileAssetSource : AssetSource {
    private val root = File("src/main/assets")

    override fun open(path: String): InputStream = File(root, path).inputStream()
}
