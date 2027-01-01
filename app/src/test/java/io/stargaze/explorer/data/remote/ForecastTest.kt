package io.stargaze.explorer.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForecastTest {
    private val start = 1_800_000_000_000L
    private fun hours(vararg cloud: Double?) = Forecast(cloud.mapIndexed { i, c -> SkyHour(start + i * Forecast.HOUR, c, c?.let { 10 - i.toDouble() }) }, start)

    @Test
    fun `missing hours stay unknown instead of becoming a number`() {
        val f = hours(null, null, null)
        assertNull(f.meanCloud(start, start + 2 * Forecast.HOUR)); assertNull(f.clearest(start, start + 2 * Forecast.HOUR))
        assertNull(f.at(start)!!.cloudCover)
    }

    @Test
    fun `hours beyond the forecast are unknown`() {
        val f = hours(10.0, 20.0)
        assertNull(f.at(start + 5 * Forecast.HOUR)); assertNull(f.meanCloud(start + 9 * Forecast.HOUR, start + 12 * Forecast.HOUR))
    }

    @Test
    fun `mean and clearest stretch come from the hours in between`() {
        val f = hours(90.0, 80.0, 10.0, 20.0, 70.0)
        assertEquals(54.0, f.meanCloud(start, start + 4 * Forecast.HOUR)!!, 1e-9)
        assertEquals(start + 2 * Forecast.HOUR, f.clearest(start, start + 4 * Forecast.HOUR)!!.millis)
    }

    @Test
    fun `an empty answer is no forecast`() {
        assertNull(Forecast.of(ForecastResponse(null), start)); assertNull(Forecast.of(ForecastResponse(HourlyData(emptyList(), emptyList(), emptyList())), start))
        val f = Forecast.of(ForecastResponse(HourlyData(listOf(1_800_000_000L, 1_800_003_600L), listOf(5.0), listOf(null, 3.0))), start)!!
        assertEquals(start, f.hours[0].millis); assertEquals(5.0, f.hours[0].cloudCover!!, 0.0); assertNull(f.hours[1].cloudCover); assertEquals(3.0, f.hours[1].temperature!!, 0.0)
    }
}
