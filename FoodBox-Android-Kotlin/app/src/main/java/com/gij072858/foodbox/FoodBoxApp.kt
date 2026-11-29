package com.gij072858.foodbox

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.gij072858.foodbox.core.data.AndroidAssetSource
import com.gij072858.foodbox.core.data.FoodBoxRepository
import com.gij072858.foodbox.core.data.ImageManifest
import com.gij072858.foodbox.core.data.RoomFoodBoxRepository
import com.gij072858.foodbox.core.data.db.FoodBoxDatabase
import com.gij072858.foodbox.core.data.prefs.PrefsStore
import com.gij072858.foodbox.core.data.secret.AndroidKeyStoreKeyProvider
import com.gij072858.foodbox.core.data.secret.SecretStore
import com.gij072858.foodbox.core.data.seed.SeedImporter
import com.gij072858.foodbox.core.service.KitchenStore
import com.gij072858.foodbox.core.service.catalog.CatalogIndex
import com.gij072858.foodbox.core.service.matcher.MatcherService
import com.gij072858.foodbox.core.service.nutrition.NutritionCatalog
import com.gij072858.foodbox.core.service.pantry.PantryOps
import com.gij072858.foodbox.core.service.video.BilibiliVideoProxy
import com.gij072858.foodbox.core.service.video.OkHttpBiliHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

private val Context.prefsDataStore: DataStore<Preferences> by preferencesDataStore(name = PrefsStore.FILE_NAME)

// 凭据单独一个文件，manifest 备份规则把它排除
private val Context.secretsDataStore: DataStore<Preferences> by preferencesDataStore(name = SecretStore.FILE_NAME)

/** 手动依赖容器；不引入 DI 框架 */
class FoodBoxApp : Application() {
    /** App 级派生数据的作用域，进程存活期间不取消 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: FoodBoxDatabase by lazy { FoodBoxDatabase.build(this) }
    val repository: FoodBoxRepository by lazy { RoomFoodBoxRepository(database) }
    // 不能叫 assets：会与 Context.getAssets() 冲突
    val assetSource by lazy { AndroidAssetSource(assets) }
    val seedImporter: SeedImporter by lazy { SeedImporter(database, assetSource) }
    val images: ImageManifest by lazy { ImageManifest(assetSource) }
    val prefs: PrefsStore by lazy { PrefsStore(prefsDataStore) }
    val secrets: SecretStore by lazy { SecretStore(secretsDataStore, AndroidKeyStoreKeyProvider()) }
    val m3 by lazy { com.gij072858.foodbox.core.data.M3Repository(database) }
    val backups by lazy { com.gij072858.foodbox.core.service.backup.BackupManager(database, java.io.File(filesDir, "backups"), BuildConfig.VERSION_NAME) }
    val ai by lazy { com.gij072858.foodbox.core.service.ai.DeepSeekClient(secrets, repository,
        { assetSource.open("data/sichu_rules.md").use { it.readBytes().decodeToString() } }) }

    // 以下三份内置资产首次访问时解析，调用方放在 Default / IO 上；与桌面端一样不建表
    val matcher: MatcherService by lazy { MatcherService.load(assetSource) }
    val nutrition: NutritionCatalog by lazy { NutritionCatalog.load(assetSource) }
    val catalog: CatalogIndex by lazy { CatalogIndex.load(assetSource) }

    val pantryOps: PantryOps by lazy { PantryOps(repository, catalog) }
    val kitchen: KitchenStore by lazy { KitchenStore(repository, prefs, { matcher }, { nutrition }, appScope) }

    val http: OkHttpClient by lazy { OkHttpClient() }
    val videoProxy: BilibiliVideoProxy by lazy { BilibiliVideoProxy(http = OkHttpBiliHttp(http)) }
}
