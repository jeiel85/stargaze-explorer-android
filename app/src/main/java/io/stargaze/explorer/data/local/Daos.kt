package io.stargaze.explorer.data.local

import androidx.room.*
import io.stargaze.explorer.data.model.CommunityPost
import io.stargaze.explorer.data.model.ObservationLog
import io.stargaze.explorer.data.model.PlaceReview
import io.stargaze.explorer.data.model.StargazingPlace
import kotlinx.coroutines.flow.Flow

@Dao
interface ObservationLogDao {
    @Query("SELECT * FROM observation_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<ObservationLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ObservationLog): Long

    @Update
    suspend fun updateLog(log: ObservationLog)

    @Delete
    suspend fun deleteLog(log: ObservationLog)
}

@Dao
interface StargazingPlaceDao {
    @Query("SELECT * FROM stargazing_places ORDER BY id ASC")
    fun getAllPlaces(): Flow<List<StargazingPlace>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaces(places: List<StargazingPlace>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaceIfMissing(place: StargazingPlace): Long

    @Query("SELECT * FROM stargazing_places WHERE id = :placeId")
    suspend fun getPlaceById(placeId: Int): StargazingPlace?

    @Query("UPDATE stargazing_places SET ratingSum = ratingSum + :rating, ratingCount = ratingCount + 1 WHERE id = :placeId")
    suspend fun addReviewRating(placeId: Int, rating: Float)

    @Query(
        "UPDATE stargazing_places SET name = :name, address = :address, " +
            "description = :description, lightPollution = :lightPollution, " +
            "altitude = :altitude, tip = :tip, latitude = :latitude, " +
            "longitude = :longitude WHERE id = :id"
    )
    suspend fun updatePlaceMetadata(
        id: Int,
        name: String,
        address: String,
        description: String,
        lightPollution: String,
        altitude: String,
        tip: String,
        latitude: Double,
        longitude: Double
    )

    @Query(
        "UPDATE stargazing_places SET " +
            "ratingSum = COALESCE((SELECT SUM(rating) FROM place_reviews WHERE placeId = stargazing_places.id), 0), " +
            "ratingCount = COALESCE((SELECT COUNT(*) FROM place_reviews WHERE placeId = stargazing_places.id), 0)"
    )
    suspend fun recomputeAllRatingsFromReviews()
}

@Dao
interface PlaceReviewDao {
    @Query("SELECT * FROM place_reviews WHERE placeId = :placeId ORDER BY timestamp DESC")
    fun getReviewsByPlaceId(placeId: Int): Flow<List<PlaceReview>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReview(review: PlaceReview)

    @Query("DELETE FROM place_reviews WHERE authorName IN (:authors)")
    suspend fun deleteReviewsByAuthors(authors: List<String>): Int
}

/**
 * The community tab was removed: posts never left the device, so there was no community.
 * The table stays (dropping it would bump the schema and wipe user data through the
 * destructive migration); only clean-up queries remain.
 */
@Dao
interface CommunityPostDao {
    @Query("DELETE FROM community_posts WHERE authorName IN (:authors)")
    suspend fun deletePostsByAuthors(authors: List<String>): Int

    @Query("DELETE FROM community_posts WHERE content LIKE :prefix || '%'")
    suspend fun deletePostsByContentPrefix(prefix: String): Int
}
