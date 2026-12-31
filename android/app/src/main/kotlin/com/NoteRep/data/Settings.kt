package com.NoteRep.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class Settings(
    /** Local id of the child on this phone. Never changes, even after joining the backend. */
    val localChildId: String? = null,
    val childName: String = "",
    val childAge: Int? = null,
    val classCode: String? = null,
    val remoteChildId: String? = null,
    val childToken: String? = null,
    val familyCode: String? = null,
    val parentToken: String? = null,
    val parentChildId: String? = null,
    val parentChildName: String? = null,
    val readAloud: Boolean = true,
    val smartHelp: Boolean = false,
    val calibrationIndex: Int = 0,
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val localChildId = stringPreferencesKey("local_child_id")
        val childName = stringPreferencesKey("child_name")
        val childAge = intPreferencesKey("child_age")
        val classCode = stringPreferencesKey("class_code")
        val remoteChildId = stringPreferencesKey("remote_child_id")
        val childToken = stringPreferencesKey("child_token")
        val familyCode = stringPreferencesKey("family_code")
        val parentToken = stringPreferencesKey("parent_token")
        val parentChildId = stringPreferencesKey("parent_child_id")
        val parentChildName = stringPreferencesKey("parent_child_name")
        val readAloud = booleanPreferencesKey("read_aloud")
        val smartHelp = booleanPreferencesKey("smart_help")
        val calibrationIndex = intPreferencesKey("calibration_index")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): Settings = settings.first()

    suspend fun update(change: (Settings) -> Settings) {
        context.dataStore.edit { prefs -> prefs.write(change(prefs.toSettings())) }
    }

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }

    private fun Preferences.toSettings() = Settings(
        localChildId = this[Keys.localChildId],
        childName = this[Keys.childName].orEmpty(),
        childAge = this[Keys.childAge],
        classCode = this[Keys.classCode],
        remoteChildId = this[Keys.remoteChildId],
        childToken = this[Keys.childToken],
        familyCode = this[Keys.familyCode],
        parentToken = this[Keys.parentToken],
        parentChildId = this[Keys.parentChildId],
        parentChildName = this[Keys.parentChildName],
        readAloud = this[Keys.readAloud] ?: true,
        smartHelp = this[Keys.smartHelp] ?: false,
        calibrationIndex = this[Keys.calibrationIndex] ?: 0,
    )

    private fun MutablePreferences.write(s: Settings) {
        fun <T> put(key: Preferences.Key<T>, value: T?) {
            if (value == null) remove(key) else set(key, value)
        }
        put(Keys.localChildId, s.localChildId)
        put(Keys.childName, s.childName)
        put(Keys.childAge, s.childAge)
        put(Keys.classCode, s.classCode)
        put(Keys.remoteChildId, s.remoteChildId)
        put(Keys.childToken, s.childToken)
        put(Keys.familyCode, s.familyCode)
        put(Keys.parentToken, s.parentToken)
        put(Keys.parentChildId, s.parentChildId)
        put(Keys.parentChildName, s.parentChildName)
        put(Keys.readAloud, s.readAloud)
        put(Keys.smartHelp, s.smartHelp)
        put(Keys.calibrationIndex, s.calibrationIndex)
    }
}
