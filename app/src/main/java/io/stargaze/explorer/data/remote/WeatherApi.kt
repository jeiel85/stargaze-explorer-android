package io.stargaze.explorer.data.remote

import android.util.Log
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import kotlin.math.round

@JsonClass(generateAdapter = true)
data class WeatherResponse(
    @Json(name = "latitude") val latitude: Double,
    @Json(name = "longitude") val longitude: Double,
    @Json(name = "current") val current: CurrentWeatherData?
)

@JsonClass(generateAdapter = true)
data class CurrentWeatherData(
    @Json(name = "time") val time: String,
    @Json(name = "temperature_2m") val temperature: Double,
    @Json(name = "cloud_cover") val cloudCover: Double, // 0 to 100 percentage
    @Json(name = "relative_humidity_2m") val humidity: Double
)

interface WeatherService {
    @GET("v1/forecast")
    suspend fun getStargazingWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,cloud_cover,relative_humidity_2m",
        @Query("timezone") timezone: String = "auto"
    ): WeatherResponse
}

/** Open-Meteo only needs the area, not the exact spot: coordinates are sent rounded to about 1 km. */
internal fun roundCoordinate(value: Double): Double = round(value * 100.0) / 100.0

object WeatherApiClient {
    private const val BASE_URL = "https://api.open-meteo.com/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val service: WeatherService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(WeatherService::class.java)
    }

    /**
     * Current conditions, or null when the request failed. Callers treat null as
     * "weather unknown" and must not invent values for it.
     */
    suspend fun fetchCurrent(latitude: Double, longitude: Double): CurrentWeatherData? = withContext(Dispatchers.IO) {
        try {
            service.getStargazingWeather(roundCoordinate(latitude), roundCoordinate(longitude)).current
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("WeatherApiClient", "Weather request failed", e)
            null
        }
    }
}
