package com.gij072858.foodbox.core.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gij072858.foodbox.core.data.db.dao.AppMetaDao
import com.gij072858.foodbox.core.data.db.dao.ItemDao
import com.gij072858.foodbox.core.data.db.dao.JournalDao
import com.gij072858.foodbox.core.data.db.dao.MemberDao
import com.gij072858.foodbox.core.data.db.dao.ProfileDao
import com.gij072858.foodbox.core.data.db.dao.RecipeDao
import com.gij072858.foodbox.core.data.db.dao.RecordDao
import com.gij072858.foodbox.core.data.db.dao.ScheduleDao
import com.gij072858.foodbox.core.data.db.dao.SettlementDao
import com.gij072858.foodbox.core.data.db.entity.AppMetaEntity
import com.gij072858.foodbox.core.data.db.entity.CookJournalEntity
import com.gij072858.foodbox.core.data.db.entity.ItemEntity
import com.gij072858.foodbox.core.data.db.entity.MemberProfileEntity
import com.gij072858.foodbox.core.data.db.entity.ProfileEntity
import com.gij072858.foodbox.core.data.db.entity.RecipeEntity
import com.gij072858.foodbox.core.data.db.entity.RecordEntity
import com.gij072858.foodbox.core.data.db.entity.ScheduleItemEntity
import com.gij072858.foodbox.core.data.db.entity.SichuProfileEntity
import com.gij072858.foodbox.core.data.db.entity.StepEntity
import com.gij072858.foodbox.core.data.db.entity.UserProfileEntity

/** 版本号与桌面端 SchemaVersion 对齐 */
const val SCHEMA_VERSION = 3

@Database(
    entities = [
        AppMetaEntity::class,
        ItemEntity::class,
        RecipeEntity::class,
        StepEntity::class,
        ScheduleItemEntity::class,
        RecordEntity::class,
        ProfileEntity::class,
        UserProfileEntity::class,
        SichuProfileEntity::class,
        MemberProfileEntity::class,
        CookJournalEntity::class,
    ],
    version = SCHEMA_VERSION,
    exportSchema = true,
)
abstract class FoodBoxDatabase : RoomDatabase() {
    abstract fun appMeta(): AppMetaDao
    abstract fun items(): ItemDao
    abstract fun recipes(): RecipeDao
    abstract fun schedule(): ScheduleDao
    abstract fun settlement(): SettlementDao
    abstract fun records(): RecordDao
    abstract fun profiles(): ProfileDao
    abstract fun members(): MemberDao
    abstract fun journal(): JournalDao

    companion object {
        const val FILE_NAME = "foodbox.db"

        fun build(context: Context): FoodBoxDatabase =
            Room.databaseBuilder(context, FoodBoxDatabase::class.java, FILE_NAME)
                .addCallback(SeedRowsCallback)
                .build()

        fun inMemory(context: Context): FoodBoxDatabase =
            Room.inMemoryDatabaseBuilder(context, FoodBoxDatabase::class.java)
                .addCallback(SeedRowsCallback)
                .build()
    }
}

/** 对应 migrations.go v2 末尾两条 INSERT：一行账号、一位本人成员 */
internal object SeedRowsCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        db.execSQL("INSERT OR IGNORE INTO profiles(id) VALUES(1)")
        db.execSQL(
            "INSERT INTO member_profiles(name, role, is_self) " +
                "SELECT '本人', 'adult', 1 WHERE NOT EXISTS (SELECT 1 FROM member_profiles)",
        )
    }
}
