package io.stargaze.explorer.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.stargaze.explorer.data.model.PlaceCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Reads settings files as 1.3 wrote them. 1.1 kept its settings in memory only, so it left no file. */
class UserPrefsTest {
    @get:Rule val folder = TemporaryFolder()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val store by lazy { PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "user_prefs.preferences_pb") } }

    @After fun close() = scope.cancel()

    private fun saved(vararg pairs: Preferences.Pair<*>): UserSettings = runBlocking { store.edit { it.putAll(*pairs) }; UserPrefs(store).current() }

    private fun place(name: String, latitude: Double, longitude: Double) =
        arrayOf<Preferences.Pair<*>>(stringPreferencesKey("last_location_name") to name, doublePreferencesKey("last_latitude") to latitude, doublePreferencesKey("last_longitude") to longitude)

    @Test
    fun `reminders, name and subscriptions of 1_3 carry over`() {
        val s = saved(
            stringPreferencesKey("nickname") to "별지기", stringPreferencesKey("avatar") to "galaxy", booleanPreferencesKey("alert_enabled") to true,
            intPreferencesKey("alert_hour") to 20, stringSetPreferencesKey("subscribed_events") to setOf("PER-2027"), *place("종로구", 37.57, 126.98),
        )
        assertEquals("별지기", s.nickname); assertEquals("galaxy", s.avatar); assertTrue(s.alertEnabled); assertEquals(20, s.alertHour); assertEquals(setOf("PER-2027"), s.subscribedEvents)
        assertEquals(37.57, s.lastLatitude!!, 1e-9); assertEquals(126.98, s.lastLongitude!!, 1e-9); assertEquals("종로구", s.lastLocationName)
        assertTrue("a place read from the device stays tied to the device", s.followsDevice)
    }

    @Test
    fun `a listed spot saved with a wrong position is moved to the right one`() {
        val s = saved(*place("강릉 안반데기", 37.6256, 128.9881)); val right = PlaceCatalog.ALL.first { it.id == 1 }
        assertEquals(right.latitude, s.lastLatitude!!, 1e-9); assertEquals(right.longitude, s.lastLongitude!!, 1e-9); assertFalse(s.followsDevice)
    }

    @Test
    fun `nothing saved means defaults and no reminder`() {
        val s = saved()
        assertEquals(UserSettings(), s); assertNull(s.lastLatitude); assertFalse(s.alertEnabled); assertFalse(s.followsDevice)
    }

    @Test
    fun `a place picked from the list is not overwritten by the device`() {
        val s = runBlocking { UserPrefs(store).run { setLastLocation(35.18, 129.08, "부산", followsDevice = false); current() } }
        assertEquals("부산", s.lastLocationName); assertFalse(s.followsDevice)
    }
}
