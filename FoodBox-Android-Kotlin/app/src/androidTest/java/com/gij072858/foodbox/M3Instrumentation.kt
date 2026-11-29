package com.gij072858.foodbox

import android.app.Activity
import android.app.Instrumentation
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import com.gij072858.foodbox.core.data.*
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.backup.BackupManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.io.File

/** Framework-only instrumentation: no extra test dependencies or changes to the user's database. */
class M3Instrumentation : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }
    override fun onStart() {
        val result = Bundle()
        try {
            runBlocking {
                val directory = File(targetContext.cacheDir,"m3-native-${System.nanoTime()}").apply { check(mkdirs()) }
                val context = object : ContextWrapper(targetContext) { override fun getFilesDir(): File = directory }
                val source = File(directory,"source.jpg")
                val bitmap = Bitmap.createBitmap(3200,2000,Bitmap.Config.ARGB_8888)
                try { bitmap.eraseColor(android.graphics.Color.rgb(130,180,90)); source.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it)) } }
                finally { bitmap.recycle() }
                val photo = PrivatePhotos.copy(context,Uri.fromFile(source))
                val avatar = PrivatePhotos.copy(context,Uri.fromFile(source),true)
                listOf(photo to 1600,avatar to 512).forEach { (path,limit) ->
                    val file = File(path)
                    check(file.canonicalPath.startsWith(directory.canonicalPath + File.separator))
                    check(file.extension == "webp" && file.length() > 0)
                    val header = file.inputStream().use { it.readNBytes(12) }
                    check(header.copyOfRange(0,4).decodeToString() == "RIFF" && header.copyOfRange(8,12).decodeToString() == "WEBP")
                    val dimensions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path,dimensions)
                    check(dimensions.outWidth == limit && dimensions.outHeight == limit*2000/3200) { "Unexpected image dimensions" }
                }
                check(File(photo).parentFile?.name == "journal_photos" && File(avatar).parentFile?.name == "avatars")
                val db = FoodBoxDatabase.inMemory(targetContext)
                try {
                    val repository = RoomFoodBoxRepository(db)
                    val features = M3Repository(db)
                    val recipe = repository.createRecipe(Recipe(name = "QA 临时菜",mainCategory = "蔬菜",baseServings = 2))
                    features.saveJournal(CookJournal(date = "2026-11-27",note = "QA",photoPaths = listOf(photo)))
                    features.saveIdentity("QA",avatar)
                    repository.metaSet("ai.usage","must-not-export")
                    val manager = BackupManager(db,File(directory,"backups"),"native-test")
                    val snapshot = manager.export()
                    check(snapshot["tables"]!!.jsonObject.keys == BackupManager.TABLES.keys)
                    check(!snapshot.toString().contains("must-not-export"))
                    check(snapshot["tables"]!!.jsonObject["cookJournal"]!!.jsonArray.single().jsonObject["photoPaths"] is JsonArray)
                    manager.restore(snapshot)
                    check(features.journals.first().single().photoPaths.single() == photo)
                    db.openHelper.writableDatabase.execSQL("CREATE TRIGGER qa_import_failure BEFORE INSERT ON recipes BEGIN SELECT RAISE(ABORT, 'native-injected'); END")
                    var rolledBack = false
                    try { manager.restore(snapshot) } catch(e: Exception) { rolledBack = e.message.orEmpty().contains("native-injected") }
                    check(rolledBack && repository.recipe(recipe)?.name == "QA 临时菜")
                } finally { db.close() }
                result.putString("stream","M3 native checks passed: WebP 1600/512, private photo/avatar directories, ten-table backup, secret exclusion, journal round trip, atomic import rollback.\n")
            }
            finish(Activity.RESULT_OK,result)
        } catch(error: Throwable) {
            result.putString("stream",error.stackTraceToString())
            finish(Activity.RESULT_CANCELED,result)
        }
    }
}
