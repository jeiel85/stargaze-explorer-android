package io.stargaze.explorer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.stargaze.explorer.astro.Night
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.data.astro.MeteorShowerCalendar
import io.stargaze.explorer.data.astro.MeteorShowerPeak
import io.stargaze.explorer.data.local.AppDatabase
import io.stargaze.explorer.data.location.LocationProvider
import io.stargaze.explorer.data.model.ObservationLog
import io.stargaze.explorer.data.model.PlaceReview
import io.stargaze.explorer.data.model.StargazingPlace
import io.stargaze.explorer.data.photo.JournalPhotoStore
import io.stargaze.explorer.data.prefs.UserPrefs
import io.stargaze.explorer.data.prefs.UserSettings
import io.stargaze.explorer.data.remote.Forecast
import io.stargaze.explorer.data.remote.WeatherApiClient
import io.stargaze.explorer.data.remote.roundCoordinate
import io.stargaze.explorer.ui.pages.seenFrom
import io.stargaze.explorer.data.repository.StargazingRepository
import io.stargaze.explorer.notify.AlertScheduler
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.sky.SkyController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The place whose sky is shown. */
data class SkyPlace(val name: String, val site: Site, val followsDevice: Boolean)

enum class SkyLight(val korean: String, val glow: Float) { CITY("도시", 0.72f), SUBURB("교외", 0.36f), MOUNTAIN("산속", 0.05f) }

sealed interface Weather {
    data object Loading : Weather
    data object Unknown : Weather
    data class Known(val forecast: Forecast) : Weather
}

class SkyModel(application: Application) : AndroidViewModel(application) {

    private val prefs = UserPrefs(application)
    private val repository = AppDatabase.getDatabase(application).let {
        StargazingRepository(it.observationLogDao(), it.stargazingPlaceDao(), it.placeReviewDao(), it.communityPostDao())
    }

    val controller = SkyController()

    private fun <T> Flow<T>.held(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    /** Null until the saved settings have been read. */
    val settings: StateFlow<UserSettings?> = prefs.settings.map { it as UserSettings? }.held(null)
    val catalog: StateFlow<SkyCatalog?> = MutableStateFlow<SkyCatalog?>(null).also { f ->
        viewModelScope.launch(Dispatchers.IO) { f.value = SkyCatalog.get(application) }
    }
    /** A place looked at for a while, from an old entry or the list of dark places. Reminders keep to the saved one. */
    val visiting = MutableStateFlow<SkyPlace?>(null)
    val place: StateFlow<SkyPlace> = combine(prefs.settings.map(::placeOf), visiting) { home, away -> away ?: home }.distinctUntilChanged().held(SEOUL)
    val logs: StateFlow<List<ObservationLog>> = repository.allLogs.held(emptyList())
    val places: StateFlow<List<StargazingPlace>> = repository.allPlaces.held(emptyList())
    val reviews: StateFlow<List<PlaceReview>> = repository.allReviews.held(emptyList())

    val showers: List<MeteorShowerPeak> = MeteorShowerCalendar.upcoming(System.currentTimeMillis())

    /** Ticks whenever the app comes forward, so tonight's plan does not go stale. */
    private val refreshed = MutableStateFlow(System.currentTimeMillis())
    val tonight: StateFlow<Tonight?> = combine(place, catalog.filterNotNull(), refreshed) { p, c, now -> Tonight.plan(now, p.site, c, showers) as Tonight? }
        .flowOn(Dispatchers.Default).held(null)

    val weather = MutableStateFlow<Weather>(Weather.Loading)
    val placeWeather = MutableStateFlow<Map<Int, Forecast>>(emptyMap())
    val locating = MutableStateFlow(false)
    /** One-off words for the viewer, shown briefly. */
    val notice = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            // Remove data earlier builds made up before the catalogue is written.
            repository.runFakeSeedCleanupOnce(application)
            repository.checkAndSeedDatabase()
        }
        // The reminder schedule lives in WorkManager and survives restarts; this only repairs it
        // when the switch is on but the work is missing (for example after app data restore).
        viewModelScope.launch {
            val saved = prefs.settings.first()
            if (saved.alertEnabled) AlertScheduler.scheduleNightAlert(application, saved.alertHour, replace = false)
            openSky(placeOf(saved).site)
            // onForeground came before the settings were read, so the first look at where the device is happens here.
            if (saved.followsDevice) locate(quiet = true)
        }
        viewModelScope.launch { combine(place, refreshed) { p, _ -> p.site }.collectLatest { loadWeather(it) } }
    }

    /** The evening the app opened on by day. Nobody chose it: it gives way when the app comes back, and entries do not use it. */
    private var opening: Long? = null

    /** By day there is nothing to see, so the app opens on the sky of the coming night. */
    private fun openSky(site: Site) {
        if (opening != null && controller.chosenTime == opening) controller.chosenTime = null
        val now = System.currentTimeMillis()
        if (controller.chosenTime == null && Night.sunAltitude(now, site) > OPEN_TONIGHT_ABOVE) {
            opening = Night.coming(now, site).let { it.dark ?: it.starsOut }?.plus(3_600_000L)
            controller.chosenTime = opening
        }
    }

    /** When a new entry was seen: the past moment picked on the sky, or now. */
    fun entryTime(): Long { val now = System.currentTimeMillis(); return controller.chosenTime?.takeIf { it != opening && it < now } ?: now }

    private suspend fun loadWeather(site: Site) {
        val old = loaded?.takeIf { it.first == site }?.second
        weather.value = old?.let(Weather::Known) ?: Weather.Loading
        if (old != null && System.currentTimeMillis() - old.fetchedAt < 30 * 60_000L) return
        val fresh = WeatherApiClient.fetch(site.latitude, site.longitude)
        if (fresh != null) { loaded = site to fresh; weather.value = Weather.Known(fresh) } else if (old == null) weather.value = Weather.Unknown
    }
    private var loaded: Pair<Site, Forecast>? = null

    fun retryWeather() { weather.value = Weather.Loading; loaded = null; refreshed.value = System.currentTimeMillis() }

    fun onForeground() {
        refreshed.value = System.currentTimeMillis()
        if (settings.value != null) openSky(place.value.site)
        if (settings.value?.followsDevice == true) locate(quiet = true)
    }

    private var locateJob: Job? = null

    /** Sets the sky by the device's approximate position. Call only with the permission granted. */
    fun locate(quiet: Boolean = false) {
        // A quiet look gives way to one that was asked for.
        if (locateJob?.isActive == true) { if (quiet || locating.value) return; locateJob?.cancel() }
        val app = getApplication<Application>()
        if (!LocationProvider.hasLocationPermission(app)) return
        if (!quiet) visiting.value = null
        locateJob = viewModelScope.launch {
            if (!quiet) locating.value = true
            try {
                val found = LocationProvider.fetchCurrentLocation(app)
                if (found != null) prefs.setLastLocation(roundCoordinate(found.latitude), roundCoordinate(found.longitude), found.displayName, followsDevice = true)
                else if (!quiet) notice.value = "위치를 찾지 못했어요. 기기의 위치 설정을 확인하거나 목록에서 골라 주세요."
            } finally { if (!quiet) locating.value = false }
        }
    }

    fun visit(name: String, site: Site) { visiting.value = SkyPlace(name, site, followsDevice = false) }

    /** Back to the saved place and the present moment. */
    fun comeBack() { visiting.value = null; controller.chosenTime = null }

    fun setPlace(name: String, site: Site) { locateJob?.cancel(); visiting.value = null; viewModelScope.launch { prefs.setLastLocation(site.latitude, site.longitude, name, followsDevice = false) } }

    fun setSkyLight(light: SkyLight) { viewModelScope.launch { prefs.setSkyLight(light.ordinal) } }
    fun setRedLight(on: Boolean) { viewModelScope.launch { prefs.setRedLight(on) } }
    fun setNickname(name: String) { viewModelScope.launch { prefs.setProfile(name.trim().ifEmpty { UserSettings.DEFAULT_NICKNAME }, settings.value?.avatar ?: UserSettings.DEFAULT_AVATAR) } }

    // Journal

    /** [at] is the moment observed. The place is kept rounded so the same sky can be shown again. */
    fun saveEntry(original: ObservationLog?, figure: String, at: Long, location: String, notes: String, rating: Float, weather: String, photo: String?, site: Site?) {
        viewModelScope.launch {
            val date = format("yyyy-MM-dd", at); val time = format("HH:mm", at)
            if (original == null) {
                repository.insertLog(
                    ObservationLog(
                        constellationName = figure, date = date, time = time, location = location, notes = notes, rating = rating, weather = weather, photoUri = photo,
                        observerName = settings.value?.nickname ?: UserSettings.DEFAULT_NICKNAME, timestamp = at,
                    ).seenFrom(site)
                )
            } else {
                val same = at == original.timestamp      // the words written then stay, whatever zone the device is in now
                repository.updateLog(original.copy(constellationName = figure, date = if (same) original.date else date, time = if (same) original.time else time, timestamp = at, location = location, notes = notes, rating = rating, weather = weather, photoUri = photo).seenFrom(site))
                if (original.photoUri != photo) deletePhoto(original.photoUri)
            }
        }
    }

    fun deleteEntry(log: ObservationLog) { viewModelScope.launch { repository.deleteLog(log); deletePhoto(log.photoUri) } }

    /** Removes a photo that was attached in the editor but never saved with an entry. */
    fun discardPhoto(name: String?) { viewModelScope.launch { deletePhoto(name) } }

    private suspend fun deletePhoto(value: String?) = withContext(Dispatchers.IO) { JournalPhotoStore.delete(getApplication<Application>().filesDir, value) }

    // Places
    fun addReview(placeId: Int, content: String, rating: Float) {
        viewModelScope.launch { repository.addReview(placeId, settings.value?.nickname ?: UserSettings.DEFAULT_NICKNAME, content.trim(), rating) }
    }
    fun deleteReview(review: PlaceReview) { viewModelScope.launch { repository.deleteReview(review) } }

    fun loadPlaceWeather() {
        viewModelScope.launch {
            val stale = System.currentTimeMillis() - 60 * 60_000L
            for (p in places.value) {
                if ((placeWeather.value[p.id]?.fetchedAt ?: 0) > stale) continue
                val f = WeatherApiClient.fetch(p.latitude, p.longitude) ?: break      // offline: do not try the rest
                placeWeather.value = placeWeather.value + (p.id to f)
            }
        }
    }

    // Reminders
    fun setAlertEnabled(on: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            // If the switch could not be saved it stays as it was, and so does the schedule.
            if (!prefs.setAlertEnabled(on)) return@launch
            if (on) {
                // The worker checks the saved place, so the one on screen is saved with the switch.
                if (settings.value?.lastLatitude == null) SEOUL.let { prefs.setLastLocation(it.site.latitude, it.site.longitude, it.name, false) }
                AlertScheduler.scheduleNightAlert(app, settings.value?.alertHour ?: UserSettings.DEFAULT_ALERT_HOUR, replace = true)
            } else AlertScheduler.cancelNightAlert(app)
        }
    }

    fun setAlertHour(hour: Int) {
        viewModelScope.launch {
            if (prefs.setAlertHour(hour) && settings.value?.alertEnabled == true) AlertScheduler.scheduleNightAlert(getApplication(), hour, replace = true)
        }
    }

    /** False when the evening of the reminder has already passed. */
    fun setShowerReminder(peak: MeteorShowerPeak, on: Boolean): Boolean {
        val app = getApplication<Application>()
        val at = MeteorShowerCalendar.reminderMillis(peak.peakMillis, TimeZone.getDefault())
        if (on && at <= System.currentTimeMillis()) return false
        viewModelScope.launch {
            // The subscription is saved first: the worker only notifies for saved subscriptions.
            if (!prefs.setEventSubscribed(peak.key, on, showers.map { it.key }.toSet())) return@launch
            if (on) {
                AlertScheduler.scheduleEventAlert(
                    app, peak.key, "오늘 밤 ${peak.shower.name}",
                    "${format("M월 d일 H시", peak.peakMillis)}쯤 가장 많이 떨어져요. 달빛과 날씨에 따라 보이는 수가 달라요.", at,
                )
            } else AlertScheduler.cancelEventAlert(app, peak.key)
        }
        return true
    }

    companion object {
        val SEOUL = SkyPlace("서울", Site(37.57, 126.98), followsDevice = false)
        private const val OPEN_TONIGHT_ABOVE = -7.0

        fun placeOf(s: UserSettings): SkyPlace {
            val lat = s.lastLatitude; val lng = s.lastLongitude
            return if (lat == null || lng == null) SEOUL else SkyPlace(s.lastLocationName ?: "저장한 곳", Site(lat, lng), s.followsDevice)
        }

        fun format(pattern: String, millis: Long): String = SimpleDateFormat(pattern, Locale.KOREAN).format(Date(millis))
    }
}
