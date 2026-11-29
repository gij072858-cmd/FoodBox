package com.gij072858.foodbox.feature.recipes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.domain.Difficulty
import com.gij072858.foodbox.core.domain.Ingredient
import com.gij072858.foodbox.core.domain.Recipe
import com.gij072858.foodbox.core.domain.RecipeSource
import com.gij072858.foodbox.core.domain.Step
import com.gij072858.foodbox.core.domain.trimFloat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class IngredientDraft(name: String = "", amount: String = "", unit: String = "", required: Boolean = true, seasoning: Boolean = false) {
    var name by mutableStateOf(name)
    var amount by mutableStateOf(amount)
    var unit by mutableStateOf(unit)
    var required by mutableStateOf(required)
    var seasoning by mutableStateOf(seasoning)

    /** 编辑器不改的字段原样保留 */
    var grams: Double? = null
    var provenance: String = ""
}

@Stable
class StepDraft(text: String = "", minutes: String = "", resources: Set<String> = emptySet()) {
    var text by mutableStateOf(text)
    var minutes by mutableStateOf(minutes)
    var resources by mutableStateOf(resources)

    /** 编辑器不改的字段原样保留 */
    var original: Step? = null
}

/** 新建 / 编辑菜式；校验与丢空行规则对照 m3_recipe_editor.go formRecipe */
class RecipeEditorViewModel(private val app: FoodBoxApp, private val id: Long) : ViewModel() {
    private val repo = app.repository

    private val _events = Channel<String>(Channel.BUFFERED)
    val events: Flow<String> = _events.receiveAsFlow()

    private val _saved = Channel<Long>(Channel.CONFLATED)
    val saved: Flow<Long> = _saved.receiveAsFlow()

    var loaded by mutableStateOf(id == 0L)
        private set
    var name by mutableStateOf("")
    var mainCategory by mutableStateOf("")
    var region by mutableStateOf("")
    var cuisine by mutableStateOf("")
    var duration by mutableStateOf("")
    var servings by mutableIntStateOf(2)
    var difficulty by mutableIntStateOf(0)
    var intro by mutableStateOf("")
    var months by mutableStateOf(setOf<Int>())
    val ingredients = mutableStateListOf<IngredientDraft>()
    val steps = mutableStateListOf<StepDraft>()

    private var original: Recipe? = null

    init {
        if (id > 0) {
            viewModelScope.launch {
                val rec = withContext(Dispatchers.IO) { repo.recipe(id) }
                if (rec != null) fill(rec)
                loaded = true
            }
        } else {
            ingredients += IngredientDraft()
            steps += StepDraft()
        }
    }

    private fun fill(rec: Recipe) {
        original = rec
        name = rec.name
        mainCategory = rec.mainCategory
        region = rec.region
        cuisine = rec.cuisine
        duration = rec.durationMinutes?.let { trimFloat(it) }.orEmpty()
        servings = if (rec.baseServings > 0) rec.baseServings else 1
        difficulty = Difficulty.entries.indexOf(rec.difficulty).coerceAtLeast(0)
        intro = rec.intro
        months = rec.seasonMonths.toSet()
        ingredients.clear()
        rec.ingredients.forEach { ing ->
            ingredients += IngredientDraft(
                name = ing.name,
                amount = if (ing.amount > 0) trimFloat(ing.amount) else "",
                unit = ing.unit,
                required = ing.required,
                seasoning = ing.seasoning,
            ).also {
                it.grams = ing.grams
                it.provenance = ing.amountProvenance
            }
        }
        if (ingredients.isEmpty()) ingredients += IngredientDraft()
        steps.clear()
        rec.steps.forEach { st ->
            steps += StepDraft(
                text = st.instruction,
                minutes = st.durationMinutes?.let { trimFloat(it) }.orEmpty(),
                resources = st.resources.toSet(),
            ).also { it.original = st }
        }
        if (steps.isEmpty()) steps += StepDraft()
    }

    val editing: Boolean get() = id > 0

    /** 目录联想：前缀优先，再子串，最多 6 个 */
    fun suggest(q: String): List<String> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        val items = app.catalog.items
        val prefix = items.asSequence().filter { it.name.startsWith(t) && it.name != t }.map { it.name }
        val inner = items.asSequence().filter { !it.name.startsWith(t) && it.name.contains(t) }.map { it.name }
        return (prefix + inner).distinct().take(6).toList()
    }

    fun save() {
        viewModelScope.launch {
            val rec = try {
                buildRecipe()
            } catch (e: IllegalArgumentException) {
                _events.send(e.message.orEmpty())
                return@launch
            }
            try {
                val newId = withContext(Dispatchers.IO) {
                    if (editing) {
                        repo.updateRecipe(rec)
                        rec.id
                    } else {
                        repo.createRecipe(rec)
                    }
                }
                _events.send("已保存")
                _saved.send(newId)
            } catch (e: Exception) {
                _events.send(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** 名称必填；空食材行与空步骤丢弃；至少一步；份数至少 1；数量与时长不能为负 */
    internal fun buildRecipe(): Recipe {
        val n = name.trim()
        require(n.isNotEmpty()) { "请填写菜式名称" }
        val ings = ingredients.mapNotNull { d ->
            val inName = d.name.trim()
            if (inName.isEmpty()) return@mapNotNull null
            val amount = d.amount.trim().toDoubleOrNull() ?: 0.0
            require(amount >= 0) { "「$inName」的数量不能为负" }
            Ingredient(
                name = inName,
                amount = amount,
                unit = d.unit.trim(),
                required = d.required,
                seasoning = d.seasoning,
                grams = d.grams,
                amountProvenance = d.provenance,
            )
        }
        val sts = steps.mapNotNull { d ->
            val text = d.text.trim()
            if (text.isEmpty()) return@mapNotNull null
            val minutes = d.minutes.trim().toDoubleOrNull()
            require(minutes == null || minutes >= 0) { "步骤时长不能为负" }
            val base = d.original ?: Step()
            base.copy(
                instruction = text,
                durationMinutes = minutes?.takeIf { it > 0 },
                // 资源顺序按选项表，保持与桌面端写入一致
                resources = RecipeDetailViewModel.resourceOptions.map { it.first }.filter { it in d.resources },
            )
        }
        require(sts.isNotEmpty()) { "至少写一步步骤" }
        require(servings >= 1) { "份数至少为 1" }
        val dur = duration.trim().toDoubleOrNull()
        require(dur == null || dur >= 0) { "时长不能为负" }
        val base = original ?: Recipe(source = RecipeSource(platform = "self"))
        return base.copy(
            id = id,
            name = n,
            cuisine = cuisine.trim(),
            region = region.trim(),
            mainCategory = mainCategory.trim(),
            durationMinutes = dur?.takeIf { it > 0 },
            difficulty = Difficulty.entries[difficulty],
            baseServings = servings,
            seasonMonths = months.sorted(),
            ingredients = ings,
            intro = intro.trim(),
            steps = sts,
        )
    }
}
