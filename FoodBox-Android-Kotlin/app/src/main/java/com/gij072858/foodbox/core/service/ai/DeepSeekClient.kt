package com.gij072858.foodbox.core.service.ai

import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.data.FoodBoxRepository
import com.gij072858.foodbox.core.data.secret.*
import com.gij072858.foodbox.core.service.sichu.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** 用户自填 DeepSeek 密钥，费用由用户自己承担，本地不设次数上限 */
class DeepSeekClient(private val secrets: SecretStore, @Suppress("unused") private val repository: FoodBoxRepository,
    private val rules: () -> String,
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(90, TimeUnit.SECONDS).build(),
    @Suppress("unused") private val today: () -> LocalDate = LocalDate::now) {
    private val mutex = Mutex()
    suspend fun ping() { chat(listOf(message("user", "只回复两个字母 OK。")), false, 8) }
    suspend fun generate(input: PlanInput): MealPlan = mutex.withLock {
        generateValidated(input, rules()) { messages -> chat(messages, true, 4000) }
    }
    private suspend fun chat(messages: List<JsonObject>, json: Boolean, maxTokens: Int): String {
        val key = secrets.get(SecretKeyName.DeepSeekApiKey)?.takeIf { it.isNotBlank() } ?: error("还没有配置 AI 密钥")
        val body = buildJsonObject {
            put("model", "deepseek-chat"); put("messages", JsonArray(messages)); put("temperature", 0.7)
            put("max_tokens", maxTokens); put("stream", false)
            if (json) put("response_format", buildJsonObject { put("type", "json_object") })
        }
        val request = Request.Builder().url("https://api.deepseek.com/chat/completions")
            .header("Authorization", "Bearer $key").post(body.toString().toRequestBody("application/json".toMediaType())).build()
        return suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { if (!continuation.isCancelled) continuation.resumeWithException(IOException("连接 AI 服务失败")) }
                override fun onResponse(call: Call, response: Response) {
                    val result = runCatching { response.use {
                        check(it.isSuccessful) { "AI 服务返回 ${it.code}" }
                        val source = it.body?.source() ?: error("AI 服务没有返回内容")
                        source.request(2L * 1024 * 1024 + 1)
                        val bytes = source.buffer.readByteArray().also { bytes -> check(bytes.size <= 2 * 1024 * 1024) { "AI 回复过长" } }
                        val parsed = Json.parseToJsonElement(bytes.decodeToString()).jsonObject
                        parsed["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content ?: error("AI 服务没有返回内容")
                    } }
                    if (!continuation.isCancelled) result.fold({ continuation.resume(it) }, { continuation.resumeWithException(IllegalStateException(it.message?.takeIf { m -> !m.contains(key) } ?: "无法解析 AI 服务回复")) })
                }
            })
        }
    }
    companion object {
        fun message(role: String, text: String) = buildJsonObject { put("role", role); put("content", text) }
        fun prompt(input: PlanInput): String = buildString {
            append("【餐型】${input.style}\n【餐段】${input.meals.joinToString("、")}\n【份数】${input.servings} 人\n")
            append("每餐结构：${if(input.style == "oneBowl") "一碗端核心，最多一道汤" else if(input.style == "custom") "${input.counts.mains}荤 ${input.counts.vegs}素 ${input.counts.soups}汤" else "一荤一素一汤"}\n")
            append("【稳妥与探索】${input.exploreRatio.takeIf { it >= 0 } ?: input.profile.exploreRatio}\n")
            append("【身体档案】${input.profile}\n【同桌成员】${input.diners}\n【口味】${input.questionnaire.spicy} ${input.questionnaire.saltiness}\n")
            append("【可引用的库内菜式】id | 菜名 | 主料 | 做法 | 时长 | 主要食材\n")
            SichuPlanner.legalRecipes(input).take(240).forEach { r -> append("${r.id} | ${r.name} | ${r.mainCategory} | ${r.cuisine} | ${r.durationText} | ${r.ingredients.filter { it.required }.take(5).joinToString("、") { it.name }}\n") }
            append("只输出 JSON 对象 {\"meals\":[{\"title\":\"午餐\",\"mealStyle\":\"${input.style}\",\"dishes\":[{\"recipeId\":12,\"name\":\"菜名\"}]}],\"note\":\"一句取舍\"}。餐段必须与输入一致，recipeId 只可引用清单，本次不要给 draft，不要输出解释文字。")
        }
        fun parse(content: String): MealPlan {
            val start = content.indexOf('{'); val end = content.lastIndexOf('}')
            require(start >= 0 && end > start) { "AI 返回里找不到 JSON 对象" }
            val obj = Json.parseToJsonElement(content.substring(start, end + 1)).jsonObject
            // Go's wire format truncates floating nutrition and durations to integers.
            val normalized = JsonObject(obj + ("meals" to JsonArray(obj.getValue("meals").jsonArray.map { meal ->
                val m = meal.jsonObject
                JsonObject(m + ("dishes" to JsonArray(m.getValue("dishes").jsonArray.map { dish ->
                    JsonObject(dish.jsonObject.filterKeys { it in setOf("name","recipeId","brief","durationMinutes","waitMinutes","kcal","proteinG","serveNote","draft") }.mapValues { (key, value) ->
                        if (key in setOf("durationMinutes", "waitMinutes", "kcal", "proteinG")) JsonPrimitive(value.jsonPrimitive.doubleOrNull?.toInt() ?: 0)
                        else if (key == "recipeId" && value == JsonNull) JsonPrimitive(0) else value
                    })
                })))
            })))
            return FoodBoxJson.decodeFromJsonElement(MealPlan.serializer(), normalized)
        }
        suspend fun generateValidated(input: PlanInput, rules: String, call: suspend (List<JsonObject>) -> String): MealPlan {
            val messages = mutableListOf(message("system", rules), message("user", prompt(input)))
            var content = call(messages)
            try { return SichuPlanner.enrich(parse(content), input).also { SichuPlanner.validate(it, input) } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                messages += message("assistant", content)
                messages += message("user", "上一次输出不合格：${e.message.orEmpty().take(80)}。请只输出 JSON，recipeId 只能引用清单里的库内菜式。")
            }
            content = call(messages)
            return SichuPlanner.enrich(parse(content), input).also { SichuPlanner.validate(it, input) }
        }
    }
}
