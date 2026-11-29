package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gij072858.foodbox.core.data.seed.SeedImporter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImageManifestTest {
    private lateinit var context: Context
    private lateinit var images: ImageManifest

    @Before
    fun open() {
        context = ApplicationProvider.getApplicationContext()
        images = ImageManifest(AndroidAssetSource(context.assets))
    }

    private fun recipeNames(): List<String> {
        val text = context.assets.open(SeedImporter.RECIPES).bufferedReader().use { it.readText() }
        val arr = Json.parseToJsonElement(text) as JsonArray
        return arr.map { it.jsonObject["name"]!!.jsonPrimitive.content }
    }

    @Test
    fun everySeedRecipeHasDishImage() {
        val names = recipeNames()
        val missing = names.filter { images.recipeImage(it) == null }
        assertTrue("缺成品图：${missing.take(10)}", missing.isEmpty())
        assertEquals(names.size, images.recipeCount)
    }

    @Test
    fun dishImageFilesExist() {
        for (name in recipeNames()) {
            val path = images.recipeImagePath(name)!!
            context.assets.open("images/$path").use { assertTrue(it.read() >= 0) }
        }
    }

    @Test
    fun unknownNameFallsThrough() {
        assertNull(images.recipeImage("不存在的菜"))
        assertEquals("file:///android_asset/images/recipes/000.webp", images.recipeImage(recipeNames()[0]))
    }
}
