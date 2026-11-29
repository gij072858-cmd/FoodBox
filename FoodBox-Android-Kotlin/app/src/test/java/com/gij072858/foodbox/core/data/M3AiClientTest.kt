package com.gij072858.foodbox.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.secret.*
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.ai.DeepSeekClient
import com.gij072858.foodbox.core.service.sichu.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.LocalDate
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
class M3AiClientTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var db: FoodBoxDatabase
    private lateinit var repo: RoomFoodBoxRepository
    private lateinit var secrets: SecretStore
    private lateinit var scope: CoroutineScope
    private val requests = mutableListOf<Request>()
    private var date = LocalDate.of(2026,11,27)
    private var status = 200
    private var content = ""
    private var calls = 0
    private var advanceDate = false
    private lateinit var client: DeepSeekClient
    private val input = PlanInput(listOf(Recipe(id = 1,name = "白菜",mainCategory = "蔬菜")),style = "custom",counts = DishCounts(0,1,0),meals = listOf("午餐"))
    @Before fun setup() = runBlocking {
        db = FoodBoxDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        repo = RoomFoodBoxRepository(db)
        scope = CoroutineScope(SupervisorJob()+Dispatchers.IO)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        secrets = SecretStore(PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root,"secrets.preferences_pb") }) { key }
        secrets.set(SecretKeyName.DeepSeekApiKey,"sk-private-test")
        content = """{"meals":[{"title":"午餐","mealStyle":"custom","dishes":[{"recipeId":1,"name":"白菜"}]}]}"""
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            synchronized(requests) { requests += chain.request(); calls++ }
            if(advanceDate) { date = date.plusDays(1); advanceDate = false }
            val raw = buildJsonObject { put("choices",buildJsonArray { add(buildJsonObject { put("message",buildJsonObject { put("content",content) }) }) }) }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("mock").body(raw.toString().toResponseBody()).build()
        }.build()
        client = DeepSeekClient(secrets,repo,{ "rules" },http,{ date })
    }
    @After fun close() { scope.cancel(); db.close() }
    @Test fun requestContractSuccessAndPing() = runBlocking {
        client.ping()
        client.generate(input)
        val r = requests.last()
        assertEquals("https://api.deepseek.com/chat/completions",r.url.toString())
        assertEquals("Bearer sk-private-test",r.header("Authorization"))
        val payload = Json.parseToJsonElement(Buffer().also { r.body!!.writeTo(it) }.readUtf8()).jsonObject
        assertEquals("deepseek-chat",payload["model"]!!.jsonPrimitive.content)
        assertFalse(payload["stream"]!!.jsonPrimitive.boolean)
    }
    @Test fun invalidAndHttpFailuresDoNotLeakCredentials() = runBlocking {
        content = "bad"
        try { client.generate(input); fail() } catch (_: IllegalArgumentException) {}
        assertEquals(2,calls)
        status = 401
        try { client.generate(input); fail() } catch (e: Exception) { assertFalse(e.message.orEmpty().contains("sk-private-test")) }
        assertEquals(3,calls)
    }
}
