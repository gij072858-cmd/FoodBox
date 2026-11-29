package com.gij072858.foodbox.core.service.backup

import android.database.Cursor
import androidx.room.withTransaction
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.db.SCHEMA_VERSION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.io.File
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Portable format mirrors internal/data/backup/backup.go, not Room's schema JSON. */
class BackupManager(private val db: FoodBoxDatabase, private val directory: File,
    private val appVersion: String, private val now: () -> Instant = Instant::now) {
    suspend fun export(): JsonObject = withContext(Dispatchers.IO) { db.withTransaction { exportRows() } }

    private fun exportRows(): JsonObject {
        val tables = buildJsonObject {
            TABLES.forEach { (key, table) ->
                put(key, buildJsonArray {
                    db.openHelper.writableDatabase.query("SELECT * FROM $table ORDER BY id").use { cursor ->
                        while (cursor.moveToNext()) add(buildJsonObject {
                            cursor.columnNames.forEachIndexed { i, column -> put(camel(column), exportValue(table, column, read(cursor, i))) }
                        })
                    }
                })
            }
        }
        return buildJsonObject {
            put("app", "foodbox"); put("formatVersion", 3); put("schemaVersion", 19)
            put("engineSchemaVersion", SCHEMA_VERSION); put("appVersion", appVersion); put("exportedAt", now().toString())
            put("counts", buildJsonObject { TABLES.keys.forEach { put(it, tables.getValue(it).jsonArray.size) } })
            put("tables", tables)
        }
    }

    /** Caller presents confirmation after decode; no writes happen until this method is invoked. */
    suspend fun restore(snapshot: JsonObject): File = withContext(Dispatchers.IO) {
        val checked = decode(snapshot.toString())
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            sql.query("SELECT value FROM app_meta WHERE key = 'run_session'").use { cursor ->
                if (cursor.moveToFirst()) {
                    val active = runCatching { Json.parseToJsonElement(cursor.getString(0)).jsonObject["recipeIds"]?.jsonArray?.isNotEmpty() == true }.getOrDefault(true)
                    require(!active) { "请先结束当前烹饪，再导入备份" }
                }
            }
            // A durable pre-import snapshot is mandatory; failure leaves all business rows untouched.
            val safety = writeSnapshot(exportRows())
            CLEAR_ORDER.forEach { sql.execSQL("DELETE FROM ${TABLES.getValue(it)}") }
            val tables = checked["tables"]?.jsonObject ?: JsonObject(emptyMap())
            INSERT_ORDER.forEach { key ->
                val table = TABLES.getValue(key)
                val columns = mutableListOf<String>()
                sql.query("PRAGMA table_info(\"$table\")").use { cursor -> while (cursor.moveToNext()) columns += cursor.getString(1) }
                tables[key]?.jsonArray.orEmpty().forEach { element ->
                    val row = element.jsonObject
                    val present = columns.filter { camel(it) in row }
                    if (present.isNotEmpty()) {
                        val args = present.map { column -> importValue(table, column, row.getValue(camel(column))) }.toTypedArray()
                        sql.execSQL("INSERT INTO $table (${present.joinToString { "\"$it\"" }}) VALUES (${present.joinToString { "?" }})", args)
                    }
                }
            }
            sql.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) { "备份包含无效菜式引用" } }
            safety
        }.also { db.invalidationTracker.refreshVersionsAsync() }
    }

    private fun writeSnapshot(snapshot: JsonObject): File {
        check(directory.isDirectory || directory.mkdirs()) { "无法创建自动备份目录" }
        val name = "auto-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneId.systemDefault()).format(now()) + "-" + UUID.randomUUID().toString().take(8) + ".json"
        val target = File(directory, name)
        val temporary = File(directory, "$name.tmp")
        temporary.outputStream().use { stream -> stream.write(snapshot.toString().toByteArray()); stream.fd.sync() }
        check(temporary.renameTo(target)) { "无法完成自动备份" }
        directory.listFiles { f -> f.isFile && f.name.startsWith("auto-") && f.extension == "json" }
            ?.sortedByDescending { it.name }?.drop(5)?.forEach { check(it.delete()) { "无法轮换自动备份" } }
        return target
    }

    companion object {
        const val FORMAT_VERSION = 3
        const val COMPAT_SCHEMA_VERSION = 19
        const val MIN_SCHEMA_VERSION = 12
        val TABLES = linkedMapOf("items" to "items", "recipes" to "recipes", "steps" to "steps", "scheduleItems" to "schedule_items",
            "records" to "records", "profiles" to "profiles", "userProfiles" to "user_profiles", "sichuProfiles" to "sichu_profiles",
            "memberProfiles" to "member_profiles", "cookJournal" to "cook_journal")
        private val INSERT_ORDER = listOf("items", "recipes", "profiles", "userProfiles", "sichuProfiles", "memberProfiles", "steps", "scheduleItems", "records", "cookJournal")
        private val CLEAR_ORDER = listOf("steps", "scheduleItems", "records", "cookJournal", "recipes", "memberProfiles", "sichuProfiles", "userProfiles", "profiles", "items")
        private val BOOLS = setOf("items.opened", "items.is_custom", "items.is_depleted", "recipes.is_dish", "user_profiles.onboarded", "member_profiles.is_self")
        private val JSON_COLUMNS = setOf("recipes.season_months", "recipes.ingredients", "steps.resources", "steps.photo_paths", "profiles.favorite_recipe_ids",
            "profiles.cooked_recipe_ids", "profiles.wanted_recipe_ids", "user_profiles.cookware", "user_profiles.household_mix", "user_profiles.restrictions",
            "sichu_profiles.allergens", "sichu_profiles.health_stages", "sichu_profiles.health_tags", "sichu_profiles.nutrition_goals", "sichu_profiles.target_meals",
            "sichu_profiles.restrictions", "member_profiles.allergens", "member_profiles.health_stages", "member_profiles.health_tags", "member_profiles.nutrition_goals",
            "cook_journal.photo_paths", "cook_journal.record_ids")
        private fun camel(s: String) = s.split('_').mapIndexed { i, part -> if (i == 0) part else part.replaceFirstChar { it.uppercaseChar() } }.joinToString("")
        private fun timeColumn(col: String) = col == "planned_for" || col.endsWith("_at")
        private fun read(c: Cursor, i: Int): JsonElement = when (c.getType(i)) {
            Cursor.FIELD_TYPE_NULL -> JsonNull
            Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(c.getLong(i))
            Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(c.getDouble(i))
            else -> JsonPrimitive(c.getString(i))
        }
        internal fun exportValue(table: String, col: String, value: JsonElement): JsonElement {
            if (value == JsonNull) return value
            val p = value.jsonPrimitive
            return when {
                "$table.$col" in BOOLS -> JsonPrimitive(p.long != 0L)
                timeColumn(col) -> JsonPrimitive(Instant.ofEpochSecond(p.long).toString())
                "$table.$col" in JSON_COLUMNS -> runCatching { Json.parseToJsonElement(p.content) }.getOrDefault(value)
                else -> value
            }
        }
        internal fun importValue(table: String, col: String, value: JsonElement): Any? {
            if (value == JsonNull) return if (table == "recipes" && col == "is_dish") 1L else null
            if ("$table.$col" in JSON_COLUMNS) return if (value is JsonPrimitive && value.isString) value.content else value.toString()
            val p = value as? JsonPrimitive ?: error("备份字段 $col 类型错误")
            return when {
                "$table.$col" in BOOLS -> p.booleanOrNull?.let { if (it) 1L else 0L } ?: p.longOrNull
                    ?: p.doubleOrNull?.takeIf { it.isFinite() && it % 1.0 == 0.0 }?.toLong() ?: error("布尔字段无效")
                timeColumn(col) -> (p.longOrNull ?: if(!p.isString) p.doubleOrNull?.takeIf { it.isFinite() }?.toLong() else null)?.let { if (it > 1_000_000_000_000) it / 1000 else it }
                    ?: runCatching { Instant.parse(p.content).epochSecond }.getOrElse {
                        LocalDateTime.parse(p.content, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")).toEpochSecond(ZoneOffset.UTC)
                    }
                p.isString -> p.content
                p.longOrNull != null -> p.long
                p.doubleOrNull != null -> p.double.also { require(it.isFinite()) { "备份数值无效" } }
                else -> error("备份字段 $col 类型错误")
            }
        }
        fun decode(raw: String): JsonObject {
            val s = Json.parseToJsonElement(raw).jsonObject
            require(s["app"]?.jsonPrimitive?.content == "foodbox") { "不是食匣备份" }
            val schema = s["schemaVersion"]?.jsonPrimitive?.int?.takeUnless { it == 0 } ?: 12
            val format = s["formatVersion"]?.jsonPrimitive?.int?.takeUnless { it == 0 } ?: 1
            require(schema in 12..19 && format in 1..3) { "不支持此备份版本" }
            val tables = s["tables"]?.takeUnless { it == JsonNull }?.jsonObject ?: JsonObject(emptyMap())
            TABLES.keys.forEach { key -> tables[key]?.takeUnless { it == JsonNull }?.jsonArray?.forEach { require(it is JsonObject) { "备份记录类型错误" } } }
            return JsonObject(s + ("tables" to JsonObject(tables.mapValues { (_, v) -> if (v == JsonNull) JsonArray(emptyList()) else v })))
        }
        fun filename(now: LocalDateTime = LocalDateTime.now()) = "食匣备份-${now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.json"
    }
}
