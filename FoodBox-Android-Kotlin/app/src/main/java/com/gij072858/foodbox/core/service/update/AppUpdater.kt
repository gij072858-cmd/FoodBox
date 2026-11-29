package com.gij072858.foodbox.core.service.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.gij072858.foodbox.BuildConfig
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

// GitHub Releases download and system installation follow ScnuJw's AppUpdater.
internal class AppUpdater(private val context: Context) {
    data class Release(
        val version: String,
        val versionCode: Int,
        val notes: String,
        val url: String,
        val size: Long,
        val sha256: String,
    )

    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(API).header("Accept", "application/vnd.github+json").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "GitHub HTTP " + response.code }
            val body = requireNotNull(response.body)
            findUpdate(Json.parseToJsonElement(body.string()).jsonObject, BuildConfig.VERSION_CODE)
        }
    }

    suspend fun download(release: Release): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates")
        check(directory.isDirectory || directory.mkdirs()) { "无法创建更新缓存" }
        val apk = File.createTempFile("foodbox-", ".apk", directory)
        var verified = false
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val request = Request.Builder().url(release.url).build()
            downloadClient.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "GitHub HTTP " + response.code }
                requireNotNull(response.body).byteStream().use { input ->
                    apk.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var size = 0L
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count == -1) break
                            size += count
                            check(size <= release.size) { "安装包大小不符" }
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                        check(size == release.size) { "安装包下载不完整" }
                    }
                }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) } == release.sha256) {
                "安装包校验失败"
            }
            val archive = context.packageManager.getPackageArchiveInfo(
                apk.absolutePath,
                PackageManager.PackageInfoFlags.of(0),
            )
            check(
                archive != null &&
                    archive.packageName == context.packageName &&
                    archive.longVersionCode == release.versionCode.toLong(),
            ) {
                "安装包的应用标识或版本号不符"
            }
            verified = true
            apk
        } finally {
            if (!verified) apk.delete()
        }
    }

    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }

    companion object {
        private const val REPO = "azurenigmas/FoodBox"
        private const val API = "https://api.github.com/repos/$REPO/releases/latest"
        private val tagPattern = Regex("v[0-9]+\\.[0-9]+\\.[0-9]+")
        private val apkPattern = Regex("foodbox-android-([1-9][0-9]*)\\.apk")
        private val shaPattern = Regex("[0-9a-f]{64}")
        private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
        private val downloadClient = client.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.MINUTES)
            .build()

        internal fun findUpdate(root: JsonObject, currentCode: Int): Release? {
            val tag = root.string("tag_name") ?: return null
            if (!tagPattern.matches(tag)) return null
            val candidate = root["assets"]?.jsonArray.orEmpty()
                .map { it.jsonObject }
                .mapNotNull { asset ->
                    val version = apkPattern.matchEntire(asset.string("name").orEmpty())
                        ?.groupValues?.get(1)?.toIntOrNull()
                    version?.let { it to asset }
                }
                .maxByOrNull { it.first } ?: return null
            if (candidate.first <= currentCode) return null
            val asset = candidate.second
            val size = asset["size"]?.jsonPrimitive?.longOrNull
            val sha = asset.string("digest")?.removePrefix("sha256:").orEmpty()
            check(size != null && size in 1L..200_000_000L && shaPattern.matches(sha)) {
                "更新附件缺少有效的校验信息"
            }
            val fileName = "foodbox-android-" + candidate.first + ".apk"
            return Release(
                tag.removePrefix("v"),
                candidate.first,
                root.string("body").orEmpty(),
                "https://github.com/$REPO/releases/download/$tag/$fileName",
                size,
                sha,
            )
        }

        private fun JsonObject.string(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
    }
}
