package com.gij072858.foodbox.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.gij072858.foodbox.core.data.prefs.PrefsStore
import com.gij072858.foodbox.core.data.secret.SecretKeyName
import com.gij072858.foodbox.core.data.secret.SecretStore
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
class StoresTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    }

    @After
    fun tearDown() = scope.cancel()

    private fun store(name: String): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "$name.preferences_pb") }

    // 单测用 JVM 内存密钥代替 AndroidKeyStore
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun secretRoundTrip() = runBlocking {
        val raw = store("secrets")
        val secrets = SecretStore(raw) { key }
        assertNull(secrets.get(SecretKeyName.DeepSeekApiKey))

        secrets.set(SecretKeyName.DeepSeekApiKey, "  sk-test-123  ")
        assertEquals("sk-test-123", secrets.get(SecretKeyName.DeepSeekApiKey))

        // 落盘的是密文
        val sealed = raw.data.first()[stringPreferencesKey("deepseek-api-key")].orEmpty()
        assertFalse(sealed.contains("sk-test"))

        secrets.delete(SecretKeyName.DeepSeekApiKey)
        assertNull(secrets.get(SecretKeyName.DeepSeekApiKey))
    }

    @Test
    fun emptyValueDeletes() = runBlocking {
        val secrets = SecretStore(store("secrets2")) { key }
        secrets.set(SecretKeyName.DeepSeekApiKey, "abc")
        secrets.set(SecretKeyName.DeepSeekApiKey, "   ")
        assertNull(secrets.get(SecretKeyName.DeepSeekApiKey))
    }

    @Test
    fun valueIsTrimmed() = runBlocking {
        assertEquals("a b", SecretStore.normalize(SecretKeyName.DeepSeekApiKey, " a b "))
    }

    @Test
    fun wrongKeyReadsNull() = runBlocking {
        val raw = store("secrets4")
        SecretStore(raw) { key }.set(SecretKeyName.DeepSeekApiKey, "sk-1")
        val other = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        assertNull(SecretStore(raw) { other }.get(SecretKeyName.DeepSeekApiKey))
    }

    @Test
    fun prefsDefaultsAndRoundTrip() = runBlocking {
        val prefs = PrefsStore(store("prefs"))
        val initial = prefs.prefs.first()
        assertEquals(MotionLevel.Full, initial.motion)
        assertEquals(ThemeMode.Auto, initial.theme)
        assertTrue(initial.pantryOff)

        prefs.setMotion(MotionLevel.Lite)
        prefs.setTheme(ThemeMode.Dark)
        prefs.setPantryOff(true)
        prefs.setKeroTheme("paper")
        val now = prefs.prefs.first()
        assertEquals(MotionLevel.Lite, now.motion)
        assertEquals(ThemeMode.Dark, now.theme)
        assertEquals(true, now.pantryOff)
        assertEquals("paper", now.keroTheme)
    }

    @Test
    fun invalidValuesFallBack() = runBlocking {
        val raw = store("prefs2")
        raw.edit {
            it[PrefsStore.MOTION] = "turbo"
            it[PrefsStore.THEME] = "sepia"
        }
        val p = PrefsStore(raw).prefs.first()
        assertEquals(MotionLevel.Full, p.motion)
        assertEquals(ThemeMode.Auto, p.theme)
    }
}
