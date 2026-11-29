package com.gij072858.foodbox.feature.m3

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gij072858.foodbox.FoodBoxApp
import com.gij072858.foodbox.core.domain.*
import com.gij072858.foodbox.core.service.sichu.*
import com.gij072858.foodbox.core.service.schedule.ScheduleMeals
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.time.Instant

data class M3Data(val recipes: List<Recipe> = emptyList(), val items: List<Item> = emptyList(),
    val records: List<Record> = emptyList(), val profile: Profile = Profile(), val body: SichuProfile = SichuProfile(),
    val user: UserProfile = UserProfile(), val members: List<MemberProfile> = emptyList(), val journals: List<CookJournal> = emptyList(), val ready: Boolean = false)

class M3ViewModel(val app: FoodBoxApp) : ViewModel() {
    private val catalog = combine(app.repository.observeRecipesFull(), app.repository.observeItems(), app.m3.records, app.repository.observeProfile()) { recipes, items, records, profile -> M3Data(recipes, items, records, profile) }
    val data = combine(catalog, app.m3.body, app.m3.user, app.m3.members, app.m3.journals) { d, body, user, members, journals -> d.copy(body = body, user = user, members = members, journals = journals, ready = true) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), M3Data())
    private val messages = Channel<String>(Channel.BUFFERED)
    val events = messages.receiveAsFlow()
    var busy by mutableStateOf(false); private set
    var plan by mutableStateOf<MealPlan?>(null); private set
    var result by mutableStateOf(false)
    var engine by mutableStateOf(false)
    var meals by mutableStateOf(setOf("午餐", "晚餐")); private set
    internal var table by mutableStateOf(TableSelection()); private set
    private var soloMember by mutableStateOf<Long?>(null)
    var mode by mutableIntStateOf(0); private set
    val selectedMembers: Set<Long>
        get() = if (mode == 1) setOfNotNull(soloMember) else table.memberIds
    val dinerCount: Int
        get() = if (mode == 1) 1 else table.total
    var counts by mutableStateOf(DishCounts())
    var policy by mutableIntStateOf(0)
    var avoidRecent by mutableStateOf(true)
    var locks by mutableStateOf(setOf<Pair<Int,Int>>()); private set
    var planServings by mutableIntStateOf(2); private set
    private var input: PlanInput? = null
    private var job: Job? = null
    private var operation = 0
    private var parameterSignature: List<Any?>? = null
    fun action(block: suspend () -> Unit) { viewModelScope.launch {
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { messages.send(e.message ?: "操作失败") }
    } }
    fun notify(text: String) { viewModelScope.launch { messages.send(text) } }
    fun resetResult() { cancel(); result = false }
    fun toggleLock(mi: Int, di: Int) { if(busy) return; val key = mi to di; locks = if (key in locks) locks - key else locks + key }
    fun toggleMeal(meal: String): Boolean {
        val next = toggleMealSelection(meals, meal)
        if (next == meals) return false
        meals = next
        return true
    }

    fun selectMode(next: Int) {
        mode = next
    }

    fun selectSolo(id: Long?) { soloMember = id }

    fun retainTableMembers(members: List<MemberProfile>) {
        val ids = members.filterNot { it.isSelf }.map { it.id }.toSet()
        table = table.retainMembers(ids)
        if (soloMember !in ids) soloMember = null
    }

    fun toggleMember(id: Long): Boolean {
        val next = table.toggleMember(id)
        if (next == table && id !in table.memberIds && table.total == MaxDiners) {
            notify("一桌最多 $MaxDiners 人")
        }
        if (next == table) return false
        table = next
        return true
    }

    fun stepGuest(delta: Int): Boolean {
        val next = table.stepGuest(delta)
        if (next == table) return false
        table = next
        return true
    }
    fun cancel() { operation++; job?.cancel(); busy = false }
    fun parametersChanged(signature: List<Any?>) {
        if(parameterSignature != null && parameterSignature != signature) { cancel(); locks = emptySet(); result = false; input = null }
        parameterSignature = signature
    }
    fun generate(pantryOff: Boolean, again: Boolean = false) {
        if (busy || !data.value.ready) return
        val state = data.value
        retainTableMembers(state.members)
        val currentServings = dinerCount
        val chosenMeals = ScheduleMeals.planned.filter { it in meals }
        if (chosenMeals.isEmpty()) {
            notify("请选择餐段")
            return
        }
        busy = true
        val token = ++operation
        val currentCounts = if (mode == 0) SichuPolicies.smartCounts(currentServings) else counts
        val pickedMode = mode; val pickedPolicy = policy; val pickedAvoid = avoidRecent; val pickedEngine = engine
        val pickedMembers = selectedMembers
        val previous = plan
        val pickedLocks = if (again) locks else emptySet()
        job = viewModelScope.launch {
            try {
                val built = withContext(Dispatchers.Default) {
                    val now = Instant.now()
                    var request = PlanInput(state.recipes, null, state.profile.favoriteRecipes.toSet(),
                        state.records.filter { it.completedAt >= now.epochSecond - 30*86400 }.groupingBy { it.recipeId }.eachCount(),
                        state.records.groupBy { it.recipeId }.mapValues { (_, rows) -> rows.maxOf { it.completedAt } },
                        excludeIds = if(pickedAvoid) SichuPolicies.recent(state.records,now.epochSecond) else emptySet(),
                        now = now, style = if(pickedMode == 1) "oneBowl" else "custom", meals = chosenMeals, servings = currentServings,
                        counts = currentCounts, profile = state.body, questionnaire = state.user,
                        diners = state.members.filter { it.id in pickedMembers && !it.isSelf }, catalog = app.nutrition)
                    request = SichuPolicies.inventory(request,state.items,app.matcher,pickedPolicy,pantryOff)
                    if (again && previous != null) {
                        val locked = pickedLocks.mapNotNull { (mi,di) -> previous.meals.getOrNull(mi)?.dishes?.getOrNull(di) }
                        val unlocked = previous.dishes - locked.toSet()
                        request = request.copy(excludeIds = request.excludeIds + unlocked.map { it.recipeId }, excludeGroups = unlocked.map { it.versionGroup.ifBlank { SichuPlanner.group(it.name) } }.toSet())
                    }
                    request
                }
                val locked = pickedLocks.associateWith { (mi, di) -> previous!!.meals[mi].dishes[di] }
                var usedInput = built
                val next = withContext(Dispatchers.Default) {
                    val local: (PlanInput) -> MealPlan = { SichuPlanner.plan(it, locked) }
                    var localInput = built
                    if (!pantryOff && pickedPolicy == 1) {
                        if (locked.isEmpty()) localInput = SichuPolicies.expiring(built,state.items,app.matcher)
                    }
                    usedInput = localInput
                    if (pickedEngine) {
                        try {
                            val aiInput = localInput.copy(excludeIds = localInput.excludeIds + locked.values.map { it.recipeId },
                                excludeGroups = localInput.excludeGroups + locked.values.map { it.versionGroup.ifBlank { SichuPlanner.group(it.name) } })
                            val generated = app.ai.generate(aiInput)
                            val merged = generated.copy(meals = generated.meals.mapIndexed { mi, meal ->
                                meal.copy(dishes = meal.dishes.mapIndexed { di, dish -> locked[mi to di] ?: dish })
                            })
                            SichuPlanner.validate(merged,localInput)
                            if(!pantryOff && pickedPolicy == 0) require(merged.dishes.all { dish -> dish.recipeId != 0L && localInput.recipes.any { it.id == dish.recipeId } }) { "AI 方案不是全部齐备" }
                            merged
                        }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { messages.send("AI 暂不可用，已用本地策略"); local(localInput) }
                    } else local(localInput)
                }
                input = usedInput; plan = next; locks = pickedLocks; planServings = currentServings; result = true
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { messages.send(e.message ?: "未找到合规配餐") }
            finally { if(token == operation) busy = false }
        }
    }
    fun replace(mi: Int, di: Int) {
        if (busy || (mi to di) in locks) return
        val current = plan ?: return
        val request = input ?: return
        busy = true
        val token = ++operation
        job = viewModelScope.launch {
            try { plan = withContext(Dispatchers.Default) { SichuPlanner.replace(request, current, mi, di) }; locks = locks - (mi to di) }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { messages.send(e.message ?: "替换失败") }
            finally { if(token == operation) busy = false }
        }
    }
    fun push(done: (String) -> Unit) {
        val current = plan ?: return
        if (busy) return
        busy = true
        val token = ++operation
        job = viewModelScope.launch {
            try {
                val saved = current.dishes.count { it.recipeId != 0L }
                require(saved > 0) { "新菜草案请先在菜式页保存" }
                val (added, existing) = app.repository.transaction {
                    var inserted = 0
                    val duplicates = linkedSetOf<Long>()
                    for (meal in current.meals) for (dish in meal.dishes) {
                        if (dish.recipeId == 0L) continue
                        if (app.repository.addScheduleItem(dish.recipeId, planServings, meal.title)) inserted++
                        else duplicates += dish.recipeId
                    }
                    val originalMeals = app.repository.scheduleItems()
                        .filter { it.recipeId in duplicates }.map { ScheduleMeals.title(it.meal) }.distinct()
                    inserted to originalMeals
                }
                val feedback = buildList {
                    if (added > 0) add("已加入 $added 道")
                    if (existing.isNotEmpty()) add("重复菜保留在${existing.joinToString("、")}")
                    if (saved < current.dishes.size) add("草案暂不入队")
                }
                done(feedback.joinToString("，").ifEmpty { "菜式已在掌序" })
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { messages.send(e.message ?: "加入掌序失败") }
            finally { if(token == operation) busy = false }
        }
    }
}
