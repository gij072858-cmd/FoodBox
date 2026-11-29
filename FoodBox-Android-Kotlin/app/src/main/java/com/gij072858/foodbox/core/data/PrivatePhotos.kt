package com.gij072858.foodbox.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object PrivatePhotos {
    suspend fun copy(context: Context, uri: Uri, avatar: Boolean = false): String = withContext(Dispatchers.IO) {
        val limit = if(avatar) 512 else 1600
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)) { decoder, info, _ ->
            val scale = minOf(1.0, limit.toDouble() / maxOf(info.size.width,info.size.height))
            decoder.setTargetSize((info.size.width*scale).toInt().coerceAtLeast(1),(info.size.height*scale).toInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            val dir = File(context.filesDir, if(avatar) "avatars" else "journal_photos")
            check(dir.isDirectory || dir.mkdirs()) { "无法创建照片目录" }
            val target = File(dir, "${UUID.randomUUID()}.webp")
            val temporary = File(dir, "${target.name}.tmp")
            temporary.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY,85,it)) { "照片压缩失败" }; it.fd.sync() }
            check(temporary.renameTo(target)) { "照片保存失败" }
            target.absolutePath
        } finally { bitmap.recycle() }
    }
}
