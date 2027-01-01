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
import kotlin.math.abs
import kotlin.math.round

@JsonClass(generateAdapter = true)
data class ForecastResponse(@Json(name = "hourly") val hourly: HourlyData?)

@JsonClass(generateAdapter = true)
data class HourlyData(
    @Json(name = "time") val time: List<Long>, // unix seconds
    @Json(name = "cloud_cover") val cloudCover: List<Double?>,
    @Json(name = "temperature_2m") val temperature: List<Double?>,
)

/** One hour of the forecast. Values the service left out stay null. */
data class SkyHour(val millis: Long, val cloudCover: Double?, val temperature: Double?)

class Forecast(val hours: List<SkyHour>, val fetchedAt: Long) {

    /** The hour nearest to [millis], or null when the forecast does not reach that far. */
    fun at(millis: Long): SkyHour? = hours.minByOrNull { abs(it.millis - millis) }?.takeIf { abs(it.millis - millis) <= HOUR }

    /** Mean cloud cover between two moments, or null when no hour in between is known. */
    fun meanCloud(from: Long, to: Long): Double? =
        hours.filter { it.millis in (from - HOUR / 2)..(to + HOUR / 2) }.mapNotNull { it.cloudCover }.takeIf { it.isNotEmpty() }?.average()

    /** The clearest stretch of [length] hours between two moments, as its first hour. */
    fun clearest(from: Long, to: Long, length: Int = 2): SkyHour? {
        val inside = hours.filter { it.millis in (from - HOUR / 2)..(to + HOUR / 2) && it.cloudCover != null }
        if (inside.size < length) return inside.minByOrNull { it.cloudCover!! }
        return inside.windowed(length).minBy { w -> w.sumOf { it.cloudCover!! } }.first()
    }

    companion object {
        const val HOUR = 3_600_000L

        fun of(response: ForecastResponse, now: Long): Forecast? {
            val h = response.hourly ?: return null
            if (h.time.isEmpty()) return null
            return Forecast(h.time.mapIndexed { i, t -> SkyHour(t * 1000, h.cloudCover.getOrNull(i), h.temperature.getOrNull(i)) }, now)
        }
    }
}

interface WeatherService {
    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = "cloud_cover,temperature_2m",
        @Query("timeformat") timeFormat: String = "unixtime",
        @Query("past_hours") pastHours: Int = 18,
        @Query("forecast_days") days: Int = 3,
    ): ForecastResponse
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
     * Hour-by-hour cloud and temperature, or null when the request failed. Callers treat null as
     * "weather unknown" and must not invent values for it.
     */
    suspend fun fetch(latitude: Double, longitude: Double): Forecast? = withContext(Dispatchers.IO) {
        try {
            Forecast.of(service.getForecast(roundCoordinate(latitude), roundCoordinate(longitude)), System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("WeatherApiClient", "Weather request failed", e)
            null
        }
    }
}
