package com.gij072858.foodbox.core.data

import androidx.room.withTransaction
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.db.dao.SettleOutcome
import com.gij072858.foodbox.core.data.db.entity.AppMetaEntity
import com.gij072858.foodbox.core.data.db.entity.RecipeEntity
import com.gij072858.foodbox.core.data.db.entity.ScheduleItemEntity
import com.gij072858.foodbox.core.data.db.entity.StepEntity
import com.gij072858.foodbox.core.data.db.entity.UserProfileEntity
import com.gij072858.foodbox.core.data.mapper.encodeIds
import com.gij072858.foodbox.core.data.mapper.toDomain
import com.gij072858.foodbox.core.data.mapper.toEntity
import com.gij072858.foodbox.core.domain.Difficulty
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Item
import com.gij072858.foodbox.core.domain.Profile
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.RecipeSource
import com.gij072858.foodbox.core.domain.RunSession
import com.gij072858.foodbox.core.domain.ScheduleItem
import com.gij072858.foodbox.core.domain.SettlePreview
import com.gij072858.foodbox.core.domain.ShoppingLine
import com.gij072858.foodbox.core.domain.Step
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.schedule.SchedulePlanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

/**
 * 数据入口，方法对照 FoodBox-Go internal/repository/interfaces.go。
 * 多表写入一律包在 [transaction] 内。时间统一为 Unix 秒。
 */
interface FoodBoxRepository {
    suspend fun <T> transaction(block: suspend () -> T): T

    // 菜式
    fun observeRecipes(limit: Int): Flow<List<Recipe>>

    /** 全部菜式连同步骤，按 id 升序；任一表变动都会重发 */
    fun observeRecipesFull(): Flow<List<Recipe>>
    suspend fun recipe(id: Long): Recipe?
    suspend fun recipeCount(): Int
    suspend fun stepCount(): Int

    /** id 取 max(id)+1，与步骤同一事务写入；返回新 id */
    suspend fun createRecipe(rec: Recipe): Long

    /** replaceSteps=false 时只改菜式本身，与 Go 的 Steps == nil 一致；找不到菜式抛异常 */
    suspend fun updateRecipe(rec: Recipe, replaceSteps: Boolean = true)

    /** 步骤与掌序级联删除，records 保留 */
    suspend fun deleteRecipe(id: Long)

    // 仓库
    /** 在用在前，临期近的在前，再按名称 */
    fun observeItems(): Flow<List<Item>>
    suspend fun items(): List<Item>
    suspend fun createItem(item: Item): Long
    suspend fun createItems(items: List<Item>)
    suspend fun updateItem(item: Item)
    suspend fun editItem(id: Long, edit: (Item) -> Item)
    suspend fun deleteItem(id: Long)
    suspend fun setItemDepleted(id: Long, depleted: Boolean)

    // 掌序
    fun observeQueueCount(): Flow<Int>
    fun observeSchedule(): Flow<List<ScheduleItem>>
    suspend fun scheduleItems(): List<ScheduleItem>

    /** 已在掌序时不新增，返回 false */
    suspend fun addScheduleItem(recipeId: Long, servings: Int = 2, meal: String = ""): Boolean
    suspend fun removeScheduleItem(recipeId: Long)
    suspend fun setScheduleServings(recipeId: Long, servings: Int)
    suspend fun stoveCount(): Int
    suspend fun setStoveCount(count: Int)
    fun observeRunSession(): Flow<RunSession?>
    suspend fun loadRunSession(): RunSession?
    suspend fun saveRunSession(session: RunSession?)
    suspend fun previewSettlement(session: RunSession, matcher: MatcherService, deductPantry: Boolean): SettlePreview
    suspend fun settleRun(session: RunSession, expected: SettlePreview, matcher: MatcherService,
        deductPantry: Boolean): SettleOutcome

    // 账号
    fun observeProfile(): Flow<Profile>
    suspend fun setFavoriteRecipeIds(ids: List<Long>)

    // 购物清单手动项，存 app_meta
    fun observeShoppingExtras(): Flow<List<ShoppingLine>>
    suspend fun setShoppingExtras(lines: List<ShoppingLine>)

    suspend fun metaGet(key: String): String?
    suspend fun metaSet(key: String, value: String)
    suspend fun metaDelete(key: String)
    suspend fun <T> metaGetJson(key: String, serializer: KSerializer<T>): T?
    suspend fun <T> metaSetJson(key: String, serializer: KSerializer<T>, value: T)

    companion object {
        const val SHOPPING_EXTRAS_KEY = "shopping_extras"
        const val RUN_SESSION_KEY = "run_session"
    }
}

class RoomFoodBoxRepository(
    private val db: FoodBoxDatabase,
    private val clock: () -> Long = { System.currentTimeMillis() / 1000 },
) : FoodBoxRepository {

    override suspend fun <T> transaction(block: suspend () -> T): T = db.withTransaction { block() }

    // ---- 菜式

    override fun observeRecipes(limit: Int): Flow<List<Recipe>> =
        db.recipes().observeFirst(limit).map { rows -> rows.map { it.toDomain(emptyList()) } }

    override fun observeRecipesFull(): Flow<List<Recipe>> =
        db.recipes().observeAllWithSteps().map { rows ->
            rows.map { r -> r.recipe.toDomain(r.steps.sortedWith(compareBy({ it.orderIndex }, { it.id }))) }
        }

    override suspend fun recipe(id: Long): Recipe? {
        val row = db.recipes().get(id) ?: return null
        return row.toDomain(db.recipes().steps(id))
    }

    override suspend fun recipeCount(): Int = db.recipes().count()

    override suspend fun stepCount(): Int = db.recipes().countSteps()

    override suspend fun createRecipe(rec: Recipe): Long = db.withTransaction {
        val dao = db.recipes()
        val now = clock()
        val id = dao.maxId() + 1
        dao.insert(rec.toEntity(id, now, createdAt = now))
        dao.insertSteps(rec.steps.mapIndexed { i, st -> st.toEntity(id, i) })
        id
    }

    override suspend fun updateRecipe(rec: Recipe, replaceSteps: Boolean) {
        db.withTransaction {
            val dao = db.recipes()
            val old = dao.get(rec.id) ?: throw NoSuchElementException("foodbox: recipe ${rec.id} not found")
            // 只改可编辑列：v2 追加列与 created_at 保持原值
            dao.update(
                rec.toEntity(rec.id, clock(), createdAt = old.createdAt).copy(
                    coverImagePath = old.coverImagePath,
                    source = old.source,
                    sharerName = old.sharerName,
                    moodTag = old.moodTag,
                    reviewStatus = old.reviewStatus,
                    sharedAt = old.sharedAt,
                ),
            )
            if (replaceSteps) {
                dao.deleteSteps(rec.id)
                dao.insertSteps(rec.steps.mapIndexed { i, st -> st.toEntity(rec.id, i) })
            }
        }
    }

    override suspend fun deleteRecipe(id: Long) {
        db.withTransaction {
            // 外键已级联；显式删除，不依赖连接上的 foreign_keys 开关
            db.recipes().deleteSteps(id)
            db.schedule().deleteByRecipe(id)
            db.recipes().deleteById(id)
        }
    }

    // ---- 仓库

    override fun observeItems(): Flow<List<Item>> =
        db.items().observeOrdered().map { rows -> rows.map { it.toDomain() } }

    override suspend fun items(): List<Item> = db.items().listOrdered().map { it.toDomain() }

    override suspend fun createItem(item: Item): Long =
        db.items().insert(item.copy(id = 0, createdAt = 0).toEntity(clock()))

    override suspend fun createItems(items: List<Item>) {
        if (items.isEmpty()) return
        val now = clock()
        db.withTransaction { db.items().insertAll(items.map { it.copy(id = 0, createdAt = 0).toEntity(now) }) }
    }

    override suspend fun updateItem(item: Item) = db.items().update(item.toEntity(clock()))

    override suspend fun editItem(id: Long, edit: (Item) -> Item) = db.withTransaction {
        val current = db.items().get(id)?.toDomain() ?: return@withTransaction
        updateItem(edit(current))
    }

    override suspend fun deleteItem(id: Long) = db.items().deleteById(id)

    override suspend fun setItemDepleted(id: Long, depleted: Boolean) = db.items().setDepleted(id, depleted, clock())

    // ---- 掌序

    override fun observeQueueCount(): Flow<Int> = db.schedule().observePendingCount()

    override fun observeSchedule(): Flow<List<ScheduleItem>> =
        db.schedule().observePending().map { rows -> rows.map { it.toDomain() } }

    override suspend fun scheduleItems(): List<ScheduleItem> = db.schedule().pending().map { it.toDomain() }

    override suspend fun addScheduleItem(recipeId: Long, servings: Int, meal: String): Boolean {
        val row = ScheduleItemEntity(
            recipeId = recipeId,
            addedAt = clock(),
            servings = if (servings <= 0) 2 else servings,
            status = "pending",
            meal = meal,
        )
        return db.schedule().insertIgnore(row) != -1L
    }

    override suspend fun removeScheduleItem(recipeId: Long) = db.schedule().deleteByRecipe(recipeId)

    override suspend fun setScheduleServings(recipeId: Long, servings: Int) =
        db.schedule().setServings(recipeId, servings.coerceAtLeast(1))

    override suspend fun stoveCount(): Int =
        SchedulePlanner.clampStoves(db.profiles().userProfile()?.stoveCount ?: 2)

    override suspend fun setStoveCount(count: Int) {
        val dao = db.profiles()
        val stoves = SchedulePlanner.clampStoves(count)
        db.withTransaction {
            if (dao.userProfile() == null) dao.upsertUserProfile(UserProfileEntity(stoveCount = stoves))
            else dao.setStoveCount(stoves, clock())
        }
    }

    override fun observeRunSession(): Flow<RunSession?> =
        db.appMeta().observe(FoodBoxRepository.RUN_SESSION_KEY).map { raw ->
            raw?.let { decodeOr(it, RunSession.serializer(), RunSession()) }?.takeUnless { it.isEmpty }
        }.distinctUntilChanged()

    override suspend fun loadRunSession(): RunSession? =
        metaGetJson(FoodBoxRepository.RUN_SESSION_KEY, RunSession.serializer())?.takeUnless { it.isEmpty }

    override suspend fun saveRunSession(session: RunSession?) {
        if (session == null || session.isEmpty) metaDelete(FoodBoxRepository.RUN_SESSION_KEY)
        else metaSetJson(FoodBoxRepository.RUN_SESSION_KEY, RunSession.serializer(), session)
    }

    override suspend fun previewSettlement(session: RunSession, matcher: MatcherService,
        deductPantry: Boolean): SettlePreview = db.withTransaction {
        val queued = db.settlement().pending(session.recipeIds, session.meal)
        val recipes = queued.mapNotNull { row ->
            db.recipes().get(row.recipeId)?.toDomain(emptyList())
        }
        val portions = queued.associate { it.recipeId to (session.servings[it.recipeId] ?: it.servings) }
        val scaled = SchedulePlanner.scaleIngredients(recipes, portions)
        val changes = if (deductPantry) SchedulePlanner.planDeduction(scaled, items(), matcher) else emptyList()
        val ids = queued.map { it.recipeId }
        SettlePreview(ids, ids.size, ids.size * 10, changes)
    }

    override suspend fun settleRun(session: RunSession, expected: SettlePreview, matcher: MatcherService,
        deductPantry: Boolean): SettleOutcome =
        db.settlement().settle(session, expected, matcher, deductPantry, System.currentTimeMillis())

    // ---- 账号

    override fun observeProfile(): Flow<Profile> =
        db.profiles().observeProfile().map { it?.toDomain() ?: Profile() }.distinctUntilChanged()

    override suspend fun setFavoriteRecipeIds(ids: List<Long>) {
        db.withTransaction {
            db.profiles().ensureProfile()
            db.profiles().setFavoriteRecipeIds(encodeIds(ids))
        }
    }

    // ---- 购物清单手动项

    override fun observeShoppingExtras(): Flow<List<ShoppingLine>> =
        db.appMeta().observe(FoodBoxRepository.SHOPPING_EXTRAS_KEY).map { raw ->
            if (raw == null) emptyList() else decodeOr(raw, extraList, emptyList()).map { it.toLine() }
        }.distinctUntilChanged()

    override suspend fun setShoppingExtras(lines: List<ShoppingLine>) =
        metaSet(FoodBoxRepository.SHOPPING_EXTRAS_KEY, ColumnJson.encodeToString(extraList, lines.map { it.toExtra() }))

    // ---- app_meta

    override suspend fun metaGet(key: String): String? = db.appMeta().get(key)

    override suspend fun metaSet(key: String, value: String) = db.appMeta().set(AppMetaEntity(key, value))

    override suspend fun metaDelete(key: String) = db.appMeta().delete(key)

    override suspend fun <T> metaGetJson(key: String, serializer: KSerializer<T>): T? {
        val raw = metaGet(key) ?: return null
        return runCatching { FoodBoxJson.decodeFromString(serializer, raw) }.getOrNull()
    }

    override suspend fun <T> metaSetJson(key: String, serializer: KSerializer<T>, value: T) =
        metaSet(key, ColumnJson.encodeToString(serializer, value))
}

/** 手动清单项的持久化形状；只存手动加入时需要的四个字段 */
@Serializable
private data class ShoppingExtra(
    val name: String = "",
    val needed: Double = 0.0,
    val unit: String = "",
    val recipe: String = "",
)

private fun ShoppingExtra.toLine() = ShoppingLine(
    name = name, needed = needed, unit = unit, recipe = recipe,
    inPantry = false, depleted = false, fromPantry = false,
)

private fun ShoppingLine.toExtra() = ShoppingExtra(name, needed, unit, recipe)

private val extraList = ListSerializer(ShoppingExtra.serializer())
private val intList = ListSerializer(Int.serializer())
private val stringList = ListSerializer(String.serializer())
private val ingredientList = ListSerializer(Ingredient.serializer())

private fun <T> decodeOr(raw: String, serializer: KSerializer<T>, fallback: T): T =
    runCatching { FoodBoxJson.decodeFromString(serializer, raw) }.getOrDefault(fallback)

internal fun RecipeEntity.toDomain(steps: List<StepEntity>): Recipe = Recipe(
    id = id,
    name = name,
    cuisine = cuisine.orEmpty(),
    region = region.orEmpty(),
    mainCategory = mainCategory.orEmpty(),
    durationMinutes = durationMinutes,
    difficulty = Difficulty.of(difficulty),
    baseServings = baseServings,
    seasonMonths = decodeOr(seasonMonths, intList, emptyList()),
    ingredients = decodeOr(ingredients, ingredientList, emptyList()),
    intro = intro.orEmpty(),
    source = if (sourcePlatform.isNullOrEmpty() && sourceAuthor.isNullOrEmpty() && sourceUrl.isNullOrEmpty()) {
        null
    } else {
        RecipeSource(sourcePlatform.orEmpty(), sourceAuthor.orEmpty(), sourceUrl.orEmpty())
    },
    steps = steps.map { it.toDomain() },
    versionGroup = versionGroup.orEmpty(),
    isDish = isDish,
)

internal fun StepEntity.toDomain(): Step = Step(
    id = id,
    recipeId = recipeId,
    orderIndex = orderIndex,
    instruction = instruction,
    durationMinutes = durationMinutes,
    resources = decodeOr(resources, stringList, emptyList()),
    safetyTag = safetyTag,
    photoPaths = decodeOr(photoPaths, stringList, emptyList()),
    note = note.orEmpty(),
    videoPath = videoPath.orEmpty(),
    completionCue = completionCue.orEmpty(),
)

/** 对照 recipes_write.go recipeInsertArgs：空串写 NULL */
internal fun Recipe.toEntity(id: Long, now: Long, createdAt: Long): RecipeEntity = RecipeEntity(
    id = id,
    name = name,
    cuisine = cuisine.ifEmpty { null },
    region = region.ifEmpty { null },
    mainCategory = mainCategory.ifEmpty { null },
    durationMinutes = durationMinutes,
    difficulty = difficulty.wire,
    baseServings = baseServings,
    seasonMonths = ColumnJson.encodeToString(intList, seasonMonths),
    ingredients = ColumnJson.encodeToString(ingredientList, ingredients),
    intro = intro.ifEmpty { null },
    versionGroup = versionGroup.ifEmpty { null },
    sourcePlatform = source?.platform?.ifEmpty { null },
    sourceAuthor = source?.author?.ifEmpty { null },
    sourceUrl = source?.url?.ifEmpty { null },
    isDish = isDish,
    createdAt = createdAt,
    updatedAt = now,
)

/** 对照 stepValueArgs：序号按编辑器顺序从 1 起，调用方的 orderIndex 忽略；safetyTag 空为 none */
internal fun Step.toEntity(recipeId: Long, index: Int): StepEntity = StepEntity(
    recipeId = recipeId,
    orderIndex = index + 1,
    instruction = instruction,
    durationMinutes = durationMinutes,
    resources = ColumnJson.encodeToString(stringList, resources),
    safetyTag = safetyTag.ifEmpty { "none" },
    photoPaths = ColumnJson.encodeToString(stringList, photoPaths),
    note = note.ifEmpty { null },
    videoPath = videoPath.ifEmpty { null },
    completionCue = completionCue.ifEmpty { null },
)
