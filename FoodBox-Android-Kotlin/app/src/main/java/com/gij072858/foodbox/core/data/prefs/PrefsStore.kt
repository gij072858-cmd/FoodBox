package com.gij072858.foodbox.core.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.gij072858.foodbox.core.domain.MotionLevel
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.core.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 外观偏好；键名与桌面端 prefsData 的 JSON tag 一致 */
class PrefsStore(private val store: DataStore<Preferences>) {

    val prefs: Flow<Prefs> = store.data.map { it.toPrefs() }

    suspend fun setMotion(level: MotionLevel) = store.edit { it[MOTION] = level.wire }

    suspend fun setTheme(mode: ThemeMode) = store.edit { it[THEME] = mode.wire }

    suspend fun setKeroTheme(name: String) = store.edit { it[KERO_THEME] = name }

    suspend fun setPantryOff(off: Boolean) = store.edit { it[PANTRY_OFF] = off }

    companion object {
        const val FILE_NAME = "prefs"
        val MOTION = stringPreferencesKey("motion")
        val THEME = stringPreferencesKey("theme")
        val KERO_THEME = stringPreferencesKey("kero_theme")
        val PANTRY_OFF = booleanPreferencesKey("pantry_off")

        internal fun Preferences.toPrefs(): Prefs = Prefs(
            motion = MotionLevel.of(this[MOTION]),
            theme = ThemeMode.of(this[THEME]),
            keroTheme = this[KERO_THEME].orEmpty(),
            pantryOff = this[PANTRY_OFF] ?: true,
        )
    }
}
