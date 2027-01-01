package io.stargaze.explorer.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "observation_logs")
data class ObservationLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val constellationName: String,
    val date: String,
    val time: String,
    val location: String,
    val notes: String,
    val rating: Float, // 1.0 to 5.0 scale
    val weather: String, // e.g., "맑음", "구름조금", "안개"
    val photoUri: String?, // file name inside files/journal_photos (see JournalPhotoStore); older rows may hold a stock-picture key
    val isSynced: Boolean = false, // unused: there is no sync. Kept because dropping a column means rebuilding the table
    val observerName: String = "Stargazer",
    val timestamp: Long = System.currentTimeMillis(),
    /** Where the entry was made, rounded to about 1 km. Null for entries written before 2.0 and when the place is unknown. */
    val latitude: Double? = null,
    val longitude: Double? = null,
)

@Entity(tableName = "stargazing_places")
data class StargazingPlace(
    @PrimaryKey val id: Int,
    val name: String,
    val address: String,
    val description: String,
    val lightPollution: String, // unused since 2.0: the Bortle classes shown here had no source
    val altitude: String, // e.g., "해발 1,110m"
    val tip: String, // Tip for visit
    val latitude: Double,
    val longitude: Double,
    val ratingSum: Float = 0f,
    val ratingCount: Int = 0
) {
    val averageRating: Float
        get() = if (ratingCount > 0) ratingSum / ratingCount else 0.0f
}

@Entity(tableName = "place_reviews")
data class PlaceReview(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val placeId: Int,
    val authorName: String,
    val content: String,
    val rating: Float,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "community_posts")
data class CommunityPost(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val authorName: String,
    val authorAvatar: String, // name of default profile icon (e.g. "comet", "nebula", "supernova")
    val constellationName: String?,
    val content: String,
    val photoUri: String?, // attached photo or simulated photo
    val timestamp: Long = System.currentTimeMillis(),
    val location: String?,
    var likesCount: Int = 0,
    var commentsCount: Int = 0
)
