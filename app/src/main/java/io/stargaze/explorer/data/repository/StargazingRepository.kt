package io.stargaze.explorer.data.repository

import android.content.Context
import io.stargaze.explorer.data.local.CommunityPostDao
import io.stargaze.explorer.data.local.ObservationLogDao
import io.stargaze.explorer.data.local.PlaceReviewDao
import io.stargaze.explorer.data.local.StargazingPlaceDao
import io.stargaze.explorer.data.model.ObservationLog
import io.stargaze.explorer.data.model.PlaceReview
import io.stargaze.explorer.data.model.StargazingPlace
import io.stargaze.explorer.data.remote.CurrentWeatherData
import io.stargaze.explorer.data.remote.WeatherApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class StargazingRepository(
    private val logDao: ObservationLogDao,
    private val placeDao: StargazingPlaceDao,
    private val reviewDao: PlaceReviewDao,
    private val postDao: CommunityPostDao
) {
    // 1. Observation Logs
    val allLogs: Flow<List<ObservationLog>> = logDao.getAllLogs()

    suspend fun insertLog(log: ObservationLog): Long = withContext(Dispatchers.IO) {
        logDao.insertLog(log)
    }

    suspend fun updateLog(log: ObservationLog) = withContext(Dispatchers.IO) {
        logDao.updateLog(log)
    }

    suspend fun deleteLog(log: ObservationLog) = withContext(Dispatchers.IO) {
        logDao.deleteLog(log)
    }

    // 2. Stargazing Places
    val allPlaces: Flow<List<StargazingPlace>> = placeDao.getAllPlaces()

    suspend fun addReview(placeId: Int, author: String, content: String, rating: Float) = withContext(Dispatchers.IO) {
        reviewDao.insertReview(
            PlaceReview(placeId = placeId, authorName = author, content = content, rating = rating)
        )
        placeDao.addReviewRating(placeId, rating)
    }

    fun getReviewsForPlace(placeId: Int): Flow<List<PlaceReview>> {
        return reviewDao.getReviewsByPlaceId(placeId)
    }

    // Upsert the curated stargazing-spot catalog. Runs on every app start so new
    // entries shipped via app updates land in existing users' databases too.
    // User-submitted ratings/reviews are preserved — only metadata fields
    // (name, address, description, light pollution, altitude, tip, coords) get refreshed.
    suspend fun checkAndSeedDatabase() = withContext(Dispatchers.IO) {
        StargazingPlace.DEFAULT_PLACES.forEach { catalogPlace ->
            val existing = placeDao.getPlaceById(catalogPlace.id)
            if (existing == null) {
                placeDao.insertPlaceIfMissing(catalogPlace)
            } else {
                placeDao.updatePlaceMetadata(
                    id = catalogPlace.id,
                    name = catalogPlace.name,
                    address = catalogPlace.address,
                    description = catalogPlace.description,
                    lightPollution = catalogPlace.lightPollution,
                    altitude = catalogPlace.altitude,
                    tip = catalogPlace.tip,
                    latitude = catalogPlace.latitude,
                    longitude = catalogPlace.longitude
                )
            }
        }
    }

    // One-shot cleanups of data that earlier builds made up. Each runs at most once per device.
    suspend fun runFakeSeedCleanupOnce(context: Context) = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences("stargaze_prefs", Context.MODE_PRIVATE)

        // v1: mock reviews and community posts seeded into the database.
        if (!prefs.getBoolean(KEY_FAKE_SEED_CLEANED, false)) {
            reviewDao.deleteReviewsByAuthors(SEEDED_REVIEW_AUTHORS)
            postDao.deletePostsByAuthors(SEEDED_POST_AUTHORS)
            placeDao.recomputeAllRatingsFromReviews()
            prefs.edit().putBoolean(KEY_FAKE_SEED_CLEANED, true).apply()
        }

        // v2: the removed "sync" copied private journal notes into community posts with
        // invented like and comment counts. Remove those copies; the journal itself is untouched.
        if (!prefs.getBoolean(KEY_SYNC_COPIES_CLEANED, false)) {
            postDao.deletePostsByContentPrefix(SYNC_COPY_PREFIX)
            prefs.edit().putBoolean(KEY_SYNC_COPIES_CLEANED, true).apply()
        }
    }

    private companion object {
        const val KEY_FAKE_SEED_CLEANED = "fake_seed_cleaned_v1"
        const val KEY_SYNC_COPIES_CLEANED = "sync_copies_cleaned_v1"
        const val SYNC_COPY_PREFIX = "🌌 방금 오프라인 관측 도감 동기화를 마쳤습니다!"
        val SEEDED_REVIEW_AUTHORS = listOf("은하수홀릭", "캠핑의달인", "가평길잡이", "포토그래퍼K")
        val SEEDED_POST_AUTHORS = listOf("은하수냥", "별빛소년")
    }

    // 3. Remote data: current weather from Open-Meteo. Null means "unknown".
    suspend fun fetchWeather(lat: Double, lng: Double): CurrentWeatherData? =
        WeatherApiClient.fetchCurrent(lat, lng)
}
