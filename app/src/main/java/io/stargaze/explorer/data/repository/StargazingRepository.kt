package io.stargaze.explorer.data.repository

import android.content.Context
import android.util.Log
import io.stargaze.explorer.data.local.CommunityPostDao
import io.stargaze.explorer.data.local.ObservationLogDao
import io.stargaze.explorer.data.local.PlaceReviewDao
import io.stargaze.explorer.data.local.StargazingPlaceDao
import io.stargaze.explorer.data.model.CommunityPost
import io.stargaze.explorer.data.model.ObservationLog
import io.stargaze.explorer.data.model.PlaceReview
import io.stargaze.explorer.data.model.StargazingPlace
import io.stargaze.explorer.data.remote.CurrentWeatherData
import io.stargaze.explorer.data.remote.GeminiApiClient
import io.stargaze.explorer.data.remote.WeatherApiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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

    suspend fun deleteLog(log: ObservationLog) = withContext(Dispatchers.IO) {
        logDao.deleteLog(log)
    }

    suspend fun countUnsyncedLogs(): Int = withContext(Dispatchers.IO) {
        logDao.countUnsyncedLogs()
    }

    // Offline database sync simulation!
    suspend fun simulateSync(): Int = withContext(Dispatchers.IO) {
        val unsynced = logDao.getUnsyncedLogs()
        if (unsynced.isEmpty()) return@withContext 0

        // In a real app we would post logs to a API server here.
        // We simulate a 2-second server network delay.
        kotlinx.coroutines.delay(1800)
        
        // After sending, mark all of them as synced!
        val ids = unsynced.map { it.id }
        logDao.markLogsSynced(ids)

        // Also, automatically post a sync accomplishment to community feed for extra realistic integration!
        unsynced.forEach { log ->
            postDao.insertPost(
                CommunityPost(
                    authorName = log.observerName,
                    authorAvatar = "shooting_star",
                    constellationName = log.constellationName,
                    content = "🌌 방금 오프라인 관측 도감 동기화를 마쳤습니다! ${log.location}에서 목격한 아름다운 ${log.constellationName} 기록입니다: \"${log.notes}\"",
                    photoUri = log.photoUri,
                    timestamp = log.timestamp,
                    location = log.location,
                    likesCount = 3,
                    commentsCount = 1
                )
            )
        }
        
        return@withContext unsynced.size
    }

    // 2. Stargazing Places
    val allPlaces: Flow<List<StargazingPlace>> = placeDao.getAllPlaces()

    suspend fun getPlaceById(placeId: Int): StargazingPlace? = withContext(Dispatchers.IO) {
        placeDao.getPlaceById(placeId)
    }

    suspend fun addReview(placeId: Int, author: String, content: String, rating: Float) = withContext(Dispatchers.IO) {
        // Insert review
        reviewDao.insertReview(
            PlaceReview(placeId = placeId, authorName = author, content = content, rating = rating)
        )
        // Accumulate ratings onto the place entity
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

    // One-shot cleanup that removes the mock reviews and community posts that
    // earlier builds seeded into the local database, then recomputes each place's
    // rating stats from the surviving (real) reviews. Runs at most once per device.
    suspend fun runFakeSeedCleanupOnce(context: Context) = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences("stargaze_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_FAKE_SEED_CLEANED, false)) return@withContext

        reviewDao.deleteReviewsByAuthors(SEEDED_REVIEW_AUTHORS)
        postDao.deletePostsByAuthors(SEEDED_POST_AUTHORS)
        placeDao.recomputeAllRatingsFromReviews()

        prefs.edit().putBoolean(KEY_FAKE_SEED_CLEANED, true).apply()
    }

    private companion object {
        const val TAG = "StargazingRepository"
        const val KEY_FAKE_SEED_CLEANED = "fake_seed_cleaned_v1"
        val SEEDED_REVIEW_AUTHORS = listOf("은하수홀릭", "캠핑의달인", "가평길잡이", "포토그래퍼K")
        val SEEDED_POST_AUTHORS = listOf("은하수냥", "별빛소년")
    }

    // 3. Community Feed
    val allCommunityPosts: Flow<List<CommunityPost>> = postDao.getAllPosts()

    suspend fun createCommunityPost(authorName: String, avatar: String, constellation: String?, content: String, photoUri: String?, location: String?) = withContext(Dispatchers.IO) {
        postDao.insertPost(
            CommunityPost(
                authorName = authorName,
                authorAvatar = avatar,
                constellationName = constellation,
                content = content,
                photoUri = photoUri,
                location = location,
                likesCount = 0,
                commentsCount = 0
            )
        )
    }

    suspend fun toggleLikePost(postId: Int) = withContext(Dispatchers.IO) {
        postDao.updateLikes(postId, 1)
    }

    suspend fun addCommentPost(postId: Int) = withContext(Dispatchers.IO) {
        postDao.incrementComments(postId)
    }

    // 4. Remote Data (Real Weather API + Gemini API)
    suspend fun fetchWeather(lat: Double, lng: Double): CurrentWeatherData? = withContext(Dispatchers.IO) {
        try {
            val response = WeatherApiClient.service.getStargazingWeather(lat, lng)
            response.current
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Callers treat null as "weather unknown" and must not invent values for it.
            Log.w(TAG, "Weather request failed", e)
            null
        }
    }

    suspend fun getGeminiStargazingTip(location: String, temp: Double?, cloud: Double?): String = withContext(Dispatchers.IO) {
        GeminiApiClient.queryGeminiRecommendation(location, temp, cloud)
    }
}
