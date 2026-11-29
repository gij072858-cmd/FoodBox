package com.gij072858.foodbox.core.data.seed

import androidx.room.withTransaction
import com.gij072858.foodbox.core.data.AssetSource
import com.gij072858.foodbox.core.data.ColumnJson
import com.gij072858.foodbox.core.data.FoodBoxJson
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.db.entity.AppMetaEntity
import com.gij072858.foodbox.core.data.db.entity.RecipeEntity
import com.gij072858.foodbox.core.data.db.entity.StepEntity
import com.gij072858.foodbox.core.domain.FoodItem
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Recipe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.decodeToSequence
import java.io.FilterInputStream
import java.io.InputStream

/**
 * 首启种子导入，对照 FoodBox-Go internal/data/seed/seed.go。
 *
 * 幂等：app_meta.seed_version >= [SEED_VERSION] 时直接返回 Skipped。
 * recipes.json 流式解码，按已读字节报告进度；全部写入在一个事务内，失败整体回滚。
 */
class SeedImporter(
    private val db: FoodBoxDatabase,
    private val assets: AssetSource,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    data class Summary(
        val skipped: Boolean,
        val recipes: Int,
        val steps: Int,
        val catalogItems: Int,
        val seedVersion: Int,
    )

    private val _progress = MutableStateFlow(0f)

    /** 0f..1f，供启动页细进度条 */
    val progress: StateFlow<Float> = _progress.asStateFlow()

    @OptIn(ExperimentalSerializationApi::class)
    suspend fun run(): Summary = withContext(io) {
        _progress.value = 0f
        val current = db.appMeta().get(META_KEY)?.trim()?.toIntOrNull() ?: 0
        if (current >= SEED_VERSION) {
            _progress.value = 1f
            return@withContext Summary(
                skipped = true,
                recipes = db.recipes().count(),
                steps = db.recipes().countSteps(),
                catalogItems = 0,
                seedVersion = current,
            )
        }

        val catalog = assets.open(FOOD_ITEMS).use {
            FoodBoxJson.decodeFromStream(ListSerializer(FoodItem.serializer()), it)
        }
        _progress.value = READ_SHARE

        var recipeCount = 0
        var stepCount = 0
        db.withTransaction {
            val dao = db.recipes()
            CountingStream(assets.open(RECIPES)).use { input ->
                val sequence = FoodBoxJson.decodeToSequence(
                    input,
                    Recipe.serializer(),
                    DecodeSequenceMode.ARRAY_WRAPPED,
                )
                val recipeBatch = ArrayList<RecipeEntity>(BATCH)
                val stepBatch = ArrayList<StepEntity>(BATCH * 8)
                suspend fun flush() {
                    if (recipeBatch.isEmpty()) return
                    val from = recipeBatch.first().id
                    val to = recipeBatch.last().id
                    // 先删旧步骤：版本升级重导时步骤不翻倍
                    dao.deleteStepsBetween(from, to)
                    dao.upsert(recipeBatch)
                    dao.insertSteps(stepBatch)
                    recipeBatch.clear()
                    stepBatch.clear()
                    _progress.value = READ_SHARE + input.fraction() * (WRITE_END - READ_SHARE)
                }
                for (recipe in sequence) {
                    val id = (recipeCount + 1).toLong()
                    recipeBatch += recipe.toEntity(id)
                    recipe.steps.forEach { stepBatch += it.toEntity(id) }
                    recipeCount++
                    stepCount += recipe.steps.size
                    if (recipeBatch.size >= BATCH) flush()
                }
                flush()
            }
            db.appMeta().set(AppMetaEntity(META_KEY, SEED_VERSION.toString()))
        }
        _progress.value = 1f
        Summary(
            skipped = false,
            recipes = recipeCount,
            steps = stepCount,
            catalogItems = catalog.size,
            seedVersion = SEED_VERSION,
        )
    }

    private fun Recipe.toEntity(id: Long): RecipeEntity = RecipeEntity(
        id = id,
        name = name,
        cuisine = cuisine,
        region = region,
        mainCategory = mainCategory,
        durationMinutes = durationMinutes,
        difficulty = difficulty.wire,
        baseServings = baseServings,
        seasonMonths = ColumnJson.encodeToString(ListSerializer(Int.serializer()), seasonMonths),
        ingredients = ColumnJson.encodeToString(ListSerializer(Ingredient.serializer()), ingredients),
        intro = intro,
        versionGroup = versionGroup,
        sourcePlatform = source?.platform ?: "",
        sourceAuthor = source?.author ?: "",
        sourceUrl = source?.url ?: "",
        isDish = isDish,
    )

    private fun com.gij072858.foodbox.core.domain.Step.toEntity(recipeId: Long): StepEntity = StepEntity(
        recipeId = recipeId,
        orderIndex = orderIndex,
        instruction = instruction,
        durationMinutes = durationMinutes,
        resources = ColumnJson.encodeToString(ListSerializer(String.serializer()), resources),
        safetyTag = safetyTag,
        photoPaths = ColumnJson.encodeToString(ListSerializer(String.serializer()), photoPaths),
        note = note,
        videoPath = videoPath,
        completionCue = completionCue,
    )

    /** 统计已读字节；总长取打开时的 available()，资产流与文件流都返回全长 */
    private class CountingStream(input: InputStream) : FilterInputStream(input) {
        private val total = input.available().coerceAtLeast(1).toFloat()
        private var read = 0L

        fun fraction(): Float = (read / total).coerceIn(0f, 1f)

        override fun read(): Int = super.read().also { if (it >= 0) read++ }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) read += it }

        override fun skip(n: Long): Long = super.skip(n).also { read += it }
    }

    companion object {
        /** 跟随桌面端 SeedVersion；JSON 变更时同步递增 */
        const val SEED_VERSION = 18
        const val META_KEY = "seed_version"
        const val RECIPES = "data/recipes.json"
        const val FOOD_ITEMS = "data/food_items.json"
        private const val BATCH = 25
        private const val READ_SHARE = 0.04f
        private const val WRITE_END = 0.98f
    }
}
