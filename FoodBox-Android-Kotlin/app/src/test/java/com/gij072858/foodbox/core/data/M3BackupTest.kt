package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.backup.BackupManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Instant
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class M3BackupTest {
    private lateinit var db: FoodBoxDatabase
    private lateinit var repo: RoomFoodBoxRepository
    private lateinit var features: M3Repository
    private lateinit var dir: File
    private lateinit var backups: BackupManager
    @Before fun open() {
        val context: Context = ApplicationProvider.getApplicationContext()
        db = FoodBoxDatabase.inMemory(context); repo = RoomFoodBoxRepository(db); features = M3Repository(db)
        dir = File(context.cacheDir,"m3-${UUID.randomUUID()}")
        backups = BackupManager(db,dir,"test", { Instant.parse("2026-11-27T08:00:00Z") })
    }
    @After fun close() { db.close() }
    private fun fixture() = BackupManager.decode(javaClass.getResource("/m3/flutter-v2.json")!!.readText())
    @Test fun importsActualGoRoundTripWithoutFieldLoss() = runBlocking {
        val goSnapshot = BackupManager.decode(javaClass.getResource("/m3/go-v3.json")!!.readText())
        backups.restore(goSnapshot)
        // Go marshals integral floats as 2, SQLite REAL comes back as 2.0; JSON numbers have the same value.
        fun semantic(value: JsonElement): JsonElement = when(value) {
            is JsonObject -> JsonObject(value.mapValues { semantic(it.value) })
            is JsonArray -> JsonArray(value.map(::semantic))
            is JsonPrimitive -> if(value != JsonNull && !value.isString && value.doubleOrNull != null)
                JsonPrimitive(value.content.toBigDecimal().stripTrailingZeros()) else value
        }
        assertEquals(semantic(goSnapshot.getValue("tables")),semantic(backups.export().getValue("tables")))
    }
    @Test fun importsDesktopFixtureAndExportsTenTablesWithExactTypes() = runBlocking {
        repo.metaSet("ai.usage","private-counter")
        repo.metaSet("shopping_extras","private-device-state")
        val snapshotFile = backups.restore(fixture())
        assertTrue(snapshotFile.isFile)
        val item = repo.items().single()
        assertEquals("番茄",item.name); assertEquals(1767323045L,item.storedAt); assertTrue(item.isCustom)
        assertTrue(repo.recipe(3)!!.isDish)
        val exported = backups.export()
        val tables = exported["tables"]!!.jsonObject
        assertEquals(BackupManager.TABLES.keys,tables.keys)
        val row = tables["items"]!!.jsonArray.single().jsonObject
        assertTrue(row["isCustom"]!!.jsonPrimitive.boolean)
        assertEquals("2026-01-02T03:04:05Z",row["storedAt"]!!.jsonPrimitive.content)
        assertTrue(tables["recipes"]!!.jsonArray.single().jsonObject["ingredients"] is JsonArray)
        assertEquals("private-counter",repo.metaGet("ai.usage"))
        assertFalse(exported.toString().contains("private-device-state"))
        assertEquals(19,exported["schemaVersion"]!!.jsonPrimitive.int)
        assertEquals(3,exported["formatVersion"]!!.jsonPrimitive.int)
        // Artifact consumed by the Go overlay test; lives only under ignored build output.
        val output = File("build/m3-interop/android-v3.json"); output.parentFile.mkdirs(); output.writeText(exported.toString())
        backups.restore(exported)
        assertEquals(tables,backups.export()["tables"])
    }
    @Test fun failedTransactionRestoresAllTablesAndKeepsSafetySnapshot() = runBlocking {
        val id = repo.createRecipe(Recipe(name = "原菜",baseServings = 2))
        repo.addScheduleItem(id)
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_import BEFORE INSERT ON items BEGIN SELECT RAISE(ABORT, 'injected'); END")
        try { backups.restore(fixture()); fail("must rollback") } catch (e: Exception) { assertTrue(e.message.orEmpty().contains("injected")) }
        assertEquals("原菜",repo.recipe(id)?.name); assertEquals(1,repo.scheduleItems().size)
        assertEquals(1,dir.listFiles()!!.count { it.extension == "json" })
    }
    @Test fun snapshotFailureDoesNotTouchBusinessData() = runBlocking {
        val id = repo.createRecipe(Recipe(name = "原菜"))
        dir.writeText("not a directory")
        try { backups.restore(fixture()); fail() } catch (_: IllegalStateException) {}
        assertEquals("原菜",repo.recipe(id)?.name)
    }
    @Test fun keepsOnlyFiveAutomaticSnapshots() = runBlocking {
        repeat(7) { backups.restore(fixture()) }
        assertEquals(5,dir.listFiles()!!.count { it.name.startsWith("auto-") && it.extension == "json" })
    }
    @Test fun activeCookingBlocksImport() = runBlocking {
        val id = repo.createRecipe(Recipe(name = "烹饪中"))
        repo.saveRunSession(RunSession(recipeIds = listOf(id)))
        try { backups.restore(fixture()); fail() } catch (e: IllegalArgumentException) { assertTrue(e.message.orEmpty().contains("烹饪")) }
        assertEquals("烹饪中",repo.recipe(id)?.name)
        assertFalse(dir.exists())
    }
    @Test fun foreignKeyViolationRollsBack() = runBlocking {
        val original = repo.createRecipe(Recipe(name = "原菜"))
        val bad = fixture()
        val tables = bad["tables"]!!.jsonObject
        val invalid = JsonObject(bad + ("tables" to JsonObject(tables + ("steps" to JsonArray(listOf(buildJsonObject { put("recipeId",999); put("instruction","坏引用"); put("orderIndex",1) }))))))
        try { backups.restore(invalid); fail() } catch (_: Exception) {}
        assertNotNull(repo.recipe(original))
    }
    @Test fun acceptsLegacyVersionsAndRejectsNewWrongOrMalformed() {
        assertEquals(0,BackupManager.decode("""{"app":"foodbox"}""")["tables"]!!.jsonObject.size)
        listOf("""{"app":"other"}""","""{"app":"foodbox","schemaVersion":20}""","""{"app":"foodbox","schemaVersion":11}""",
            """{"app":"foodbox","formatVersion":4}""","""{"app":"foodbox","tables":{"recipes":[1]}}""").forEach { raw ->
            assertThrows(Exception::class.java) { BackupManager.decode(raw) }
        }
    }
    @Test fun timeAndNestedJsonConversionsPreserveDecimalsAndNulls() {
        assertEquals(1767323045L,BackupManager.importValue("items","stored_at",JsonPrimitive(1767323045000L)))
        assertEquals(1767323045L,BackupManager.importValue("items","stored_at",Json.parseToJsonElement("1.767323045e12")))
        assertEquals(1L,BackupManager.importValue("items","opened",JsonPrimitive(1.0)))
        assertEquals(1767323045L,BackupManager.importValue("items","stored_at",JsonPrimitive("2026-01-02 03:04:05")))
        assertEquals(1L,BackupManager.importValue("recipes","is_dish",JsonNull))
        assertEquals(0.5,BackupManager.importValue("recipes","duration_minutes",JsonPrimitive(0.5)))
        assertEquals("[1,2]",BackupManager.importValue("profiles","favorite_recipe_ids",JsonArray(listOf(JsonPrimitive(1),JsonPrimitive(2)))))
        assertNull(BackupManager.importValue("items","opened",JsonNull))
    }
    @Test fun bodyAndSelfMirrorInOneTransaction() = runBlocking {
        val body = SichuProfile(heightCm = 175,weightKg = 70,age = 30,allergens = "peanut",healthStages = """{"gout":"goutAcute"}""",nutritionGoals = "[\"fatLoss\"]")
        features.saveBody(body)
        assertEquals(body,features.body.first())
        val self = features.members.first().single { it.isSelf }
        assertEquals(175,self.heightCm); assertEquals(body.healthStages,self.healthStages)
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_mirror BEFORE UPDATE ON member_profiles BEGIN SELECT RAISE(ABORT, 'injected'); END")
        try { features.saveBody(body.copy(heightCm = 180)); fail() } catch (_: Exception) {}
        assertEquals(175,features.body.first().heightCm)
    }
    @Test fun onboardingWritesRestrictionsWithoutOverwritingBodyAndCannotEditSelfAsGuest() = runBlocking {
        features.saveBody(SichuProfile(heightCm = 175,weightKg = 70))
        features.saveUser(UserProfile(stoveCount = 3,onboarded = true,restrictions = "halal",allergyNote = "花生"))
        assertEquals(175,features.body.first().heightCm)
        assertEquals("halal",features.body.first().restrictions)
        assertEquals("花生",features.body.first().allergyNote)
        val self = features.members.first().single { it.isSelf }
        try { features.saveMember(self.copy(isSelf = false)); fail() } catch (_: IllegalArgumentException) {}
        assertTrue(features.members.first().single().isSelf)
    }
    @Test fun identityEditsPreserveListsXpAndJournalsRetainOneRowPerDate() = runBlocking {
        repo.setFavoriteRecipeIds(listOf(1,2)); features.saveIdentity("Azur",null)
        assertEquals(listOf(1L,2L),repo.observeProfile().first().favoriteRecipes)
        features.saveJournal(CookJournal(date = "2026-11-27",note = "午餐",photoPaths = listOf("private.webp")))
        features.saveJournal(CookJournal(date = "2026-11-27",note = "晚餐"))
        assertEquals("晚餐",features.journals.first().single().note)
    }

    @Test fun identityRejectsAnOverlongNicknameWithoutOverwritingTheSavedName() = runBlocking {
        val atLimit = "名".repeat(MaxProfileNicknameLength)
        features.saveIdentity(" $atLimit ", null)
        val failure = runCatching { features.saveIdentity(atLimit + "字", null) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertEquals(atLimit, repo.observeProfile().first().nickname)
    }
}
