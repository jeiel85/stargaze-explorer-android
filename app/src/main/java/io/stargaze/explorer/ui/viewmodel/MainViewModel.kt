package io.stargaze.explorer.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import io.stargaze.explorer.data.remote.CurrentWeatherData
import io.stargaze.explorer.data.remote.StargazingAdvisor
import io.stargaze.explorer.data.repository.StargazingRepository
import io.stargaze.explorer.notify.AlertScheduler
import io.stargaze.explorer.notify.StargazeNotifier
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** What the weather panel should show. */
enum class WeatherStatus { IDLE, LOADING, LOADED, FAILED, NO_LOCATION }

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: StargazingRepository
    private val prefs = UserPrefs(application)

    // Database state flows
    val allLogs: StateFlow<List<ObservationLog>>
    val allPlaces: StateFlow<List<StargazingPlace>>

    // Settings persisted in DataStore (profile, reminder switch and hour, event reminders)
    private val settings: StateFlow<UserSettings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings())

    val userProfile: StateFlow<UserProfile> = settings
        .map { UserProfile(it.nickname, it.avatar, titleForAvatar(it.avatar)) }
        .stateIn(
            viewModelScope, SharingStarted.Eagerly,
            UserProfile(UserSettings.DEFAULT_NICKNAME, UserSettings.DEFAULT_AVATAR, titleForAvatar(UserSettings.DEFAULT_AVATAR))
        )
    val isAlertEnabled: StateFlow<Boolean> = settings
        .map { it.alertEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val selectedAlertHour: StateFlow<Int> = settings
        .map { it.alertHour }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserSettings.DEFAULT_ALERT_HOUR)

    // Selected Stargazing Spot for details/reviews
    val selectedPlaceId = MutableStateFlow<Int?>(1)
    val selectedPlaceReviews = MutableStateFlow<List<PlaceReview>>(emptyList())

    // Location, weather and the rule-based tip
    val selectedLocationIndex = MutableStateFlow(0) // 0: GPS/Current, 1: Anbandegi, 2: Hwaaksan, 3: Beotgogae, 4: Hambacksan
    val currentLocationName = MutableStateFlow("현재 위치 확인 중…")
    val currentLatitude = MutableStateFlow(0.0)
    val currentLongitude = MutableStateFlow(0.0)
    val isResolvingLocation = MutableStateFlow(false)
    val hasResolvedLocation = MutableStateFlow(false)

    val currentWeatherData = MutableStateFlow<CurrentWeatherData?>(null)
    val weatherStatus = MutableStateFlow(WeatherStatus.IDLE)
    val recommendationTip = MutableStateFlow("위치를 확인하면 오늘 밤 관측 안내를 보여 드립니다.")
    val isLoadingTip = MutableStateFlow(false)

    // Camera backdrop of the sky chart
    val isArCameraOn = MutableStateFlow(false)

    // Sky chart drag offsets
    val skyMapDragX = MutableStateFlow(0f)
    val skyMapDragY = MutableStateFlow(0f)

    // Meteor shower peaks for the coming year, computed on the device (see MeteorShowerCalendar)
    private val upcomingPeaks: List<MeteorShowerPeak> = MeteorShowerCalendar.upcoming(System.currentTimeMillis())
    val astronomicalEvents: StateFlow<List<AstronomicalEvent>> = settings
        .map { s -> upcomingPeaks.map { toEvent(it, it.key in s.subscribedEvents) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, upcomingPeaks.map { toEvent(it, false) })

    init {
        val database = AppDatabase.getDatabase(application)
        repository = StargazingRepository(
            database.observationLogDao(),
            database.stargazingPlaceDao(),
            database.placeReviewDao(),
            database.communityPostDao()
        )

        allLogs = repository.allLogs.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )
        allPlaces = repository.allPlaces.stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
        )

        viewModelScope.launch {
            // Remove data earlier builds made up before the catalog upsert.
            repository.runFakeSeedCleanupOnce(application.applicationContext)
            repository.checkAndSeedDatabase()
        }

        // The reminder schedule lives in WorkManager and survives restarts; this only repairs it
        // when the switch is on but the work is missing (for example after app data restore).
        viewModelScope.launch {
            val saved = prefs.settings.first()
            if (saved.alertEnabled) {
                AlertScheduler.scheduleNightAlert(application, saved.alertHour, replace = false)
            }
        }

        // Observe reviews for the active place
        viewModelScope.launch {
            selectedPlaceId.collect { placeId ->
                if (placeId != null) {
                    repository.getReviewsForPlace(placeId).collect { reviews ->
                        selectedPlaceReviews.value = reviews
                    }
                }
            }
        }
    }

    private var weatherJob: Job? = null

    /**
     * Load weather and the tip for the currently selected location.
     * A newer request cancels the previous one so a slow response for a location the user
     * already left can no longer overwrite the data of the location now on screen.
     */
    private fun loadWeatherAndTips() {
        weatherJob?.cancel()
        val lat = currentLatitude.value
        val lng = currentLongitude.value
        val location = currentLocationName.value
        // LAZY start so weatherJob is assigned before the body can run and reach `finally`.
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            isLoadingTip.value = true
            weatherStatus.value = WeatherStatus.LOADING
            try {
                // The nightly reminder checks the place the user last looked at.
                prefs.setLastLocation(lat, lng, location)
                val weather = repository.fetchWeather(lat, lng)
                currentWeatherData.value = weather
                weatherStatus.value = if (weather != null) WeatherStatus.LOADED else WeatherStatus.FAILED
                // Null weather is passed through as "unknown"; nothing is invented for it.
                recommendationTip.value = StargazingAdvisor.buildOfflineRecommendation(
                    locationName = location,
                    temperature = weather?.temperature,
                    cloudCover = weather?.cloudCover,
                    month = Calendar.getInstance().get(Calendar.MONTH) + 1,
                    eventLines = nearEventLines()
                )
            } finally {
                if (weatherJob === coroutineContext[Job]) isLoadingTip.value = false
            }
        }
        weatherJob = job
        job.start()
    }

    /** Retry button of the weather panel. */
    fun retryWeather() {
        if (selectedLocationIndex.value == 0 && !hasResolvedLocation.value) {
            refreshCurrentLocation()
        } else {
            loadWeatherAndTips()
        }
    }

    /**
     * Fetch the device's current location via FusedLocation and refresh weather/tips
     * for it. Safe to call on every app launch / resume: bails out quickly when the
     * permission is missing or the location service times out.
     */
    fun refreshCurrentLocation() {
        if (selectedLocationIndex.value != 0) return // user is pinned to a preset spot
        if (isResolvingLocation.value) return
        val context = getApplication<Application>().applicationContext
        if (!LocationProvider.hasLocationPermission(context)) {
            if (!hasResolvedLocation.value) {
                currentLocationName.value = "위치 권한이 필요합니다"
                weatherStatus.value = WeatherStatus.NO_LOCATION
                recommendationTip.value =
                    "위치 권한이 없어 현재 위치의 날씨를 볼 수 없습니다. 위치 권한을 허용하거나, 위의 위치 이름을 눌러 관측 명소를 골라 주세요."
            }
            return
        }
        viewModelScope.launch {
            isResolvingLocation.value = true
            try {
                val resolved = LocationProvider.fetchCurrentLocation(context)
                // The user may have pinned a preset spot while the GPS fix was pending.
                // Then the late result must not touch the shown location at all, otherwise the
                // GPS place name would be paired with the preset spot's weather and tip.
                if (selectedLocationIndex.value != 0) return@launch
                if (resolved != null) {
                    currentLatitude.value = resolved.latitude
                    currentLongitude.value = resolved.longitude
                    currentLocationName.value = resolved.displayName
                    hasResolvedLocation.value = true
                    loadWeatherAndTips()
                } else if (!hasResolvedLocation.value) {
                    currentLocationName.value = "위치를 가져올 수 없습니다"
                    weatherStatus.value = WeatherStatus.NO_LOCATION
                    recommendationTip.value =
                        "현재 위치를 찾지 못했습니다. 기기의 위치 설정을 확인한 뒤 다시 시도하거나, 위의 위치 이름을 눌러 관측 명소를 골라 주세요."
                }
            } finally {
                isResolvingLocation.value = false
            }
        }
    }

    fun changeLocation(index: Int) {
        selectedLocationIndex.value = index
        when (index) {
            0 -> {
                if (hasResolvedLocation.value) {
                    // Keep the last GPS fix, just refresh the data for it
                    loadWeatherAndTips()
                } else {
                    currentLocationName.value = "현재 위치 확인 중…"
                }
                refreshCurrentLocation()
                return
            }
            1 -> {
                currentLocationName.value = "강릉 안반데기"
                currentLatitude.value = 37.6256
                currentLongitude.value = 128.9881
            }
            2 -> {
                currentLocationName.value = "화악산 쌈지공원"
                currentLatitude.value = 37.9943
                currentLongitude.value = 127.4339
            }
            3 -> {
                currentLocationName.value = "양평 벗고개"
                currentLatitude.value = 37.4475
                currentLongitude.value = 127.6983
            }
            4 -> {
                currentLocationName.value = "함백산 만항재"
                currentLatitude.value = 37.1622
                currentLongitude.value = 128.8913
            }
        }
        loadWeatherAndTips()
    }

    // Journal
    fun addObservationLog(constellation: String, location: String, notes: String, rating: Float, weather: String, photoUri: String?) {
        viewModelScope.launch {
            repository.insertLog(
                ObservationLog(
                    constellationName = constellation,
                    date = getTodayDateString(),
                    time = getCurrentTimeString(),
                    location = location,
                    notes = notes,
                    rating = rating,
                    weather = weather,
                    photoUri = photoUri,
                    observerName = userProfile.value.nickname
                )
            )
        }
    }

    /** Saves edits to an existing entry. Its date, time and id are kept. */
    fun updateObservationLog(original: ObservationLog, constellation: String, location: String, notes: String, rating: Float, weather: String, photoUri: String?) {
        viewModelScope.launch {
            repository.updateLog(
                original.copy(
                    constellationName = constellation,
                    location = location,
                    notes = notes,
                    rating = rating,
                    weather = weather,
                    photoUri = photoUri
                )
            )
            if (original.photoUri != photoUri) deletePhotoFile(original.photoUri)
        }
    }

    fun deleteObservationLog(log: ObservationLog) {
        viewModelScope.launch {
            repository.deleteLog(log)
            deletePhotoFile(log.photoUri)
        }
    }

    /** Removes a photo that was attached in the form but never saved with an entry. */
    fun discardPhotoFile(name: String?) {
        viewModelScope.launch { deletePhotoFile(name) }
    }

    private suspend fun deletePhotoFile(value: String?) = withContext(Dispatchers.IO) {
        JournalPhotoStore.delete(getApplication<Application>().filesDir, value)
    }

    fun submitPlaceReview(placeId: Int, content: String, rating: Float) {
        viewModelScope.launch {
            repository.addReview(placeId, userProfile.value.nickname, content, rating)
        }
    }

    // Profile
    fun saveProfile(nickname: String, avatar: String) {
        viewModelScope.launch { prefs.setProfile(nickname.trim(), avatar) }
    }

    private fun titleForAvatar(avatar: String): String {
        return when (avatar) {
            "nebula" -> "성운 관찰자"
            "comet" -> "혜성 추적자"
            "supernova" -> "초신성 탐험가"
            else -> "별지기"
        }
    }

    // Nightly clear-sky reminder
    fun setAlertEnabled(enabled: Boolean) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            // If the switch could not be saved it stays as it was, and so does the schedule.
            if (!prefs.setAlertEnabled(enabled)) return@launch
            if (enabled) {
                AlertScheduler.scheduleNightAlert(context, selectedAlertHour.value, replace = true)
            } else {
                AlertScheduler.cancelNightAlert(context)
            }
        }
    }

    fun setAlertHour(hour: Int) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            if (!prefs.setAlertHour(hour)) return@launch
            if (isAlertEnabled.value) AlertScheduler.scheduleNightAlert(context, hour, replace = true)
        }
    }

    /**
     * Shows the current conditions of the selected location as a notification right now.
     * @return false when nothing was shown (no weather loaded yet, or notifications are blocked)
     */
    fun notifyCurrentConditions(): Boolean {
        val weather = currentWeatherData.value ?: return false
        val context = getApplication<Application>()
        val title = "${currentLocationName.value} 지금 하늘"
        val message = "구름 ${weather.cloudCover.toInt()}%, 기온 ${weather.temperature}°C (Open-Meteo 기준)"
        return StargazeNotifier.post(context, StargazeNotifier.ID_CONDITIONS_NOW, title, message)
    }

    // Meteor shower reminders
    /**
     * @return false when the reminder could not be scheduled because its time has passed
     */
    fun setEventSubscribed(eventKey: String, subscribed: Boolean): Boolean {
        val context = getApplication<Application>()
        val peak = upcomingPeaks.firstOrNull { it.key == eventKey } ?: return false
        val event = toEvent(peak, subscribed)
        if (subscribed && event.reminderMillis <= System.currentTimeMillis()) return false
        viewModelScope.launch {
            // The subscription is saved first: the worker only notifies for saved subscriptions,
            // and the card shows "scheduled" only once both steps are done.
            val saved = prefs.setEventSubscribed(eventKey, subscribed, upcomingPeaks.map { it.key }.toSet())
            if (!saved) return@launch
            if (subscribed) {
                AlertScheduler.scheduleEventAlert(
                    context = context,
                    key = eventKey,
                    title = "${event.title} 극대가 가깝습니다",
                    message = "${event.date}. 달빛과 날씨에 따라 보이는 수는 크게 달라집니다.",
                    atMillis = event.reminderMillis
                )
            } else {
                AlertScheduler.cancelEventAlert(context, eventKey)
            }
        }
        return true
    }

    private fun toEvent(peak: MeteorShowerPeak, subscribed: Boolean): AstronomicalEvent {
        val zone = TimeZone.getDefault()
        val now = Calendar.getInstance(zone)
        val peakCal = Calendar.getInstance(zone).apply { timeInMillis = peak.peakMillis }
        return AstronomicalEvent(
            key = peak.key,
            title = peak.shower.name,
            date = formatPeak(peak.peakMillis, zone),
            type = "유성우",
            description = "모천체: ${peak.shower.parentBody}. 이상적인 조건에서 시간당 최대 약 ${peak.shower.zhr}개(ZHR, 국제유성기구 기준)이며, " +
                "달빛·날씨·광공해에 따라 실제로 보이는 수는 훨씬 적을 수 있습니다. 극대 시각 앞뒤 밤에 보기 좋습니다.",
            reminderMillis = MeteorShowerCalendar.reminderMillis(peak.peakMillis, zone),
            isThisMonth = peakCal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                peakCal.get(Calendar.MONTH) == now.get(Calendar.MONTH),
            isSubscribed = subscribed
        )
    }

    /** Peaks within the next two weeks, for the tip text. */
    private fun nearEventLines(): List<String> {
        val now = System.currentTimeMillis()
        val zone = TimeZone.getDefault()
        return upcomingPeaks
            .filter { it.peakMillis in now..(now + 14L * 24 * 60 * 60 * 1000) }
            .map { "${it.shower.name} (${formatPeak(it.peakMillis, zone)})" }
    }

    private fun formatPeak(millis: Long, zone: TimeZone): String {
        val format = SimpleDateFormat("yyyy년 M월 d일 H시쯤 극대", Locale.KOREAN).apply { timeZone = zone }
        return format.format(Date(millis))
    }

    // Helper utilities for date/time formatted string
    private fun getTodayDateString(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.KOREAN)
        return sdf.format(Date())
    }

    private fun getCurrentTimeString(): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.KOREAN)
        return sdf.format(Date())
    }
}

data class UserProfile(
    val nickname: String,
    val avatar: String, // name key of avatar
    val title: String
)

/** A meteor shower peak as shown on the profile tab. */
data class AstronomicalEvent(
    val key: String,
    val title: String,
    val date: String,
    val type: String,
    val description: String,
    /** When the reminder fires: 19:00 on the evening before the night closest to the peak. */
    val reminderMillis: Long,
    val isThisMonth: Boolean,
    val isSubscribed: Boolean = false
)
