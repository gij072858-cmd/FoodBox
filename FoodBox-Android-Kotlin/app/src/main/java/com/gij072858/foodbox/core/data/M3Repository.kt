package com.gij072858.foodbox.core.data

import androidx.room.withTransaction
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.db.entity.*
import com.gij072858.foodbox.core.data.mapper.*
import com.gij072858.foodbox.core.domain.*
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.*

/** Feature writes retain unrelated profile columns; self/body mirrors always share one transaction. */
class M3Repository(private val db: FoodBoxDatabase) {
    val body = db.profiles().observeBody().map { it?.toDomain() ?: SichuProfile() }
    val user = db.profiles().observeUserProfile().map { it?.toDomain() ?: UserProfile() }
    val members = db.members().observeAll().map { rows -> rows.map { it.toDomain() } }
    val records = db.records().observeAll().map { rows -> rows.map { Record(it.id, it.recipeId, it.completedAt, it.note.orEmpty(), it.xpGained, it.sessionSeconds?.toInt()) } }
    val journals = db.journal().observeAll().map { rows -> rows.map { CookJournal(it.id, it.date, strings(it.photoPaths), decodeIds(it.recordIds), it.note.orEmpty(), it.createdAt, it.updatedAt) } }
    suspend fun saveBody(p: SichuProfile) = db.withTransaction {
        require(p.heightCm >= 0 && p.weightKg >= 0 && p.age >= 0 && p.exploreRatio in 0.0..1.0) { "档案数据无效" }
        db.profiles().upsertSichuProfile(p.toEntity())
        val old = db.members().self()
        val mirror = MemberProfileEntity(id = old?.id ?: 0, name = old?.name ?: "本人", role = old?.role ?: "adult", isSelf = true,
            heightCm = p.heightCm, weightKg = p.weightKg, age = p.age, sex = p.sex, activityLevel = p.activityLevel,
            targetWeightKg = p.targetWeightKg, bodyFatPct = p.bodyFatPct, lifeStage = p.lifeStage, allergens = p.allergens,
            healthTags = p.healthTags, healthStages = p.healthStages, healthNote = p.healthNote, nutritionGoal = p.nutritionGoal,
            nutritionGoals = p.nutritionGoals, calorieTarget = p.calorieTarget)
        if (old == null) db.members().insert(mirror) else db.members().update(mirror)
    }
    suspend fun saveMember(m: MemberProfile) = db.withTransaction {
        require(m.name.isNotBlank()) { "请填写称呼" }
        require(!m.isSelf) { "本人请在身体档案编辑" }
        if (m.id == 0L) db.members().insert(m.toEntity()) else {
            val current = requireNotNull(db.members().byId(m.id)) { "成员不存在" }
            require(!current.isSelf) { "本人请在身体档案编辑" }
            db.members().update(m.toEntity())
        }
    }
    suspend fun deleteMember(m: MemberProfile) = db.withTransaction {
        val current = requireNotNull(db.members().byId(m.id)) { "成员不存在" }
        require(!current.isSelf) { "不能删除本人" }; db.members().delete(current)
    }
    suspend fun saveUser(p: UserProfile) = db.withTransaction {
        db.profiles().upsertUserProfile(p.toEntity())
        val body = db.profiles().sichuProfile() ?: SichuProfileEntity()
        db.profiles().upsertSichuProfile(body.copy(restrictions = p.restrictions.ifBlank { null },allergyNote = p.allergyNote.ifBlank { null },updatedAt = System.currentTimeMillis()/1000))
    }
    suspend fun saveIdentity(name: String, avatar: String?) = db.withTransaction {
        val nickname = name.trim()
        require(nickname.isNotEmpty()) { "请填写昵称" }
        db.profiles().ensureProfile()
        require(nickname.codePointCount(0, nickname.length) <= MaxProfileNicknameLength ||
            db.profiles().profile()?.nickname?.trim() == nickname) { "昵称最多 $MaxProfileNicknameLength 个字符" }
        db.profiles().editIdentity(nickname, avatar)
    }
    suspend fun saveShelf(wanted: Boolean, ids: List<Long>) = db.withTransaction {
        db.profiles().ensureProfile()
        if (wanted) db.profiles().setWantedRecipeIds(encodeIds(ids.distinct())) else db.profiles().setFavoriteRecipeIds(encodeIds(ids.distinct()))
    }
    suspend fun toggleShelf(wanted: Boolean, id: Long, add: Boolean) = db.withTransaction {
        db.profiles().ensureProfile()
        val p = requireNotNull(db.profiles().profile())
        val ids = decodeIds(if(wanted) p.wantedRecipeIds else p.favoriteRecipeIds)
        saveShelf(wanted,if(add) ids + id else ids - id)
    }
    suspend fun saveJournal(j: CookJournal) = db.withTransaction {
        java.time.LocalDate.parse(j.date)
        val old = db.journal().byDate(j.date)
        db.journal().upsert(CookJournalEntity(id = old?.id ?: 0, date = j.date,
            photoPaths = JsonArray(j.photoPaths.map(::JsonPrimitive)).toString(), recordIds = encodeIds(j.recordIds),
            note = j.note, createdAt = old?.createdAt ?: System.currentTimeMillis()/1000, updatedAt = System.currentTimeMillis()/1000))
    }
    companion object {
        fun strings(raw: String): List<String> = runCatching { Json.parseToJsonElement(raw).jsonArray.map { it.jsonPrimitive.content } }.getOrDefault(emptyList())
    }
}
