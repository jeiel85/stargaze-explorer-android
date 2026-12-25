package io.stargaze.explorer.data.prefs

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.userPrefsStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

data class UserSettings(
    val nickname: String = DEFAULT_NICKNAME,
    val avatar: String = DEFAULT_AVATAR,
    /** Nightly clear-sky reminder. Off until the user turns it on. */
    val alertEnabled: Boolean = false,
    val alertHour: Int = DEFAULT_ALERT_HOUR,
    /** Location the app last showed weather for; the nightly reminder checks this place. */
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastLocationName: String? = null,
    /** Keys of meteor shower peaks the user asked to be reminded of, e.g. "PER-2027". */
    val subscribedEvents: Set<String> = emptySet(),
) {
    companion object {
        const val DEFAULT_NICKNAME = "별빛 소년"
        const val DEFAULT_AVATAR = "nebula"
        const val DEFAULT_ALERT_HOUR = 22
    }
}

/** Settings that used to live only in memory and were lost on every restart. */
class UserPrefs(context: Context) {

    private val store = context.applicationContext.userPrefsStore

    val settings: Flow<UserSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            UserSettings(
                nickname = p[KEY_NICKNAME] ?: UserSettings.DEFAULT_NICKNAME,
                avatar = p[KEY_AVATAR] ?: UserSettings.DEFAULT_AVATAR,
                alertEnabled = p[KEY_ALERT_ENABLED] ?: false,
                alertHour = (p[KEY_ALERT_HOUR] ?: UserSettings.DEFAULT_ALERT_HOUR).coerceIn(0, 23),
                lastLatitude = p[KEY_LAST_LAT],
                lastLongitude = p[KEY_LAST_LNG],
                lastLocationName = p[KEY_LAST_NAME],
                subscribedEvents = p[KEY_SUBSCRIBED] ?: emptySet(),
            )
        }

    suspend fun current(): UserSettings = settings.first()

    /**
     * Each setter returns false when the value could not be written (storage error), so the
     * caller does not act as if the setting had been saved.
     */
    suspend fun setProfile(nickname: String, avatar: String): Boolean = write {
        it[KEY_NICKNAME] = nickname
        it[KEY_AVATAR] = avatar
    }

    suspend fun setAlertEnabled(enabled: Boolean): Boolean = write { it[KEY_ALERT_ENABLED] = enabled }

    suspend fun setAlertHour(hour: Int): Boolean = write { it[KEY_ALERT_HOUR] = hour.coerceIn(0, 23) }

    suspend fun setLastLocation(latitude: Double, longitude: Double, name: String): Boolean = write {
        it[KEY_LAST_LAT] = latitude
        it[KEY_LAST_LNG] = longitude
        it[KEY_LAST_NAME] = name
    }

    /** [validKeys] drops subscriptions of peaks that are no longer listed. */
    suspend fun setEventSubscribed(key: String, subscribed: Boolean, validKeys: Set<String>): Boolean = write {
        val current = (it[KEY_SUBSCRIBED] ?: emptySet()).filter { k -> k in validKeys }.toSet()
        it[KEY_SUBSCRIBED] = if (subscribed) current + key else current - key
    }

    private suspend fun write(block: (MutablePreferences) -> Unit): Boolean {
        return try {
            store.edit { block(it) }
            true
        } catch (e: IOException) {
            Log.w(TAG, "Could not save settings", e)
            false
        }
    }

    private companion object {
        const val TAG = "UserPrefs"
        val KEY_NICKNAME = stringPreferencesKey("nickname")
        val KEY_AVATAR = stringPreferencesKey("avatar")
        val KEY_ALERT_ENABLED = booleanPreferencesKey("alert_enabled")
        val KEY_ALERT_HOUR = intPreferencesKey("alert_hour")
        val KEY_LAST_LAT = doublePreferencesKey("last_latitude")
        val KEY_LAST_LNG = doublePreferencesKey("last_longitude")
        val KEY_LAST_NAME = stringPreferencesKey("last_location_name")
        val KEY_SUBSCRIBED = stringSetPreferencesKey("subscribed_events")
    }
}
