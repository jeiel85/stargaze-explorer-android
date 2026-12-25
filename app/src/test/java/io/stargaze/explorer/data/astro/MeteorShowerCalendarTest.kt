package io.stargaze.explorer.data.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/**
 * Expected peak times are the ones printed in the International Meteor Organization
 * Meteor Shower Calendars for 2026 and 2027 (UT).
 */
class MeteorShowerCalendarTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val seoul = TimeZone.getTimeZone("Asia/Seoul")

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }.timeInMillis

    private fun shower(code: String) = MeteorShowerCalendar.SHOWERS.first { it.code == code }

    private fun assertPeakNear(code: String, year: Int, expectedMillis: Long, toleranceMinutes: Int = 45) {
        val actual = MeteorShowerCalendar.peakMillis(shower(code), year)
        val diffMinutes = abs(actual - expectedMillis) / 60_000
        assertTrue("$code $year is off by $diffMinutes minutes", diffMinutes <= toleranceMinutes)
    }

    @Test
    fun `sun is at longitude zero at the March equinox of 2000`() {
        // Equinox: 2000-03-20 07:35 UT
        val longitude = MeteorShowerCalendar.solarLongitudeJ2000(utcMillis(2000, 3, 20, 7, 35))
        val distanceFromZero = minOf(longitude, 360.0 - longitude)
        assertTrue("longitude was $longitude", distanceFromZero < 0.05)
    }

    @Test
    fun `2026 peaks match the IMO calendar`() {
        assertPeakNear("QUA", 2026, utcMillis(2026, 1, 3, 21))
        assertPeakNear("LYR", 2026, utcMillis(2026, 4, 22, 19, 40))
        assertPeakNear("LEO", 2026, utcMillis(2026, 11, 17, 23, 45))
        assertPeakNear("GEM", 2026, utcMillis(2026, 12, 14, 14))
        // Perseids: "August 13, 02h to 04h UT"
        assertPeakNear("PER", 2026, utcMillis(2026, 8, 13, 3), toleranceMinutes = 90)
    }

    @Test
    fun `2027 peaks match the IMO calendar`() {
        assertPeakNear("QUA", 2027, utcMillis(2027, 1, 4, 3, 25))
        assertPeakNear("LEO", 2027, utcMillis(2027, 11, 18, 6))
        // Perseids: "August 13, 08h to 10h UT"
        assertPeakNear("PER", 2027, utcMillis(2027, 8, 13, 9), toleranceMinutes = 90)
    }

    @Test
    fun `peak dates of showers without a printed hour fall on the IMO date`() {
        fun utcDay(code: String, year: Int): Pair<Int, Int> {
            val cal = Calendar.getInstance(utc).apply {
                timeInMillis = MeteorShowerCalendar.peakMillis(shower(code), year)
            }
            return (cal.get(Calendar.MONTH) + 1) to cal.get(Calendar.DAY_OF_MONTH)
        }
        assertEquals(5 to 6, utcDay("ETA", 2026))
        assertEquals(10 to 21, utcDay("ORI", 2026))
        assertEquals(4 to 23, utcDay("LYR", 2027))
        assertEquals(10 to 22, utcDay("ORI", 2027))
        assertEquals(12 to 14, utcDay("GEM", 2027))
    }

    @Test
    fun `upcoming lists the next peak of every shower once and in order`() {
        val now = utcMillis(2026, 12, 26, 0)
        val peaks = MeteorShowerCalendar.upcoming(now)

        assertEquals(MeteorShowerCalendar.SHOWERS.size, peaks.size)
        assertEquals(MeteorShowerCalendar.SHOWERS.map { it.code }.toSet(), peaks.map { it.shower.code }.toSet())
        assertEquals("QUA-2027", peaks.first().key)
        assertEquals("GEM-2027", peaks.last().key)
        assertEquals(peaks.sortedBy { it.peakMillis }, peaks)
        assertTrue(peaks.all { it.peakMillis >= now - 86_400_000L })
        assertTrue(peaks.all { it.peakMillis <= now + 367L * 86_400_000L })
    }

    @Test
    fun `a peak from last night is still listed and never duplicated by next year's`() {
        // Half a day after the 2026 Geminid peak
        val now = utcMillis(2026, 12, 15, 2)
        val geminids = MeteorShowerCalendar.upcoming(now).filter { it.shower.code == "GEM" }
        assertEquals(listOf("GEM-2026"), geminids.map { it.key })

        // Two days after it, the next one is 2027's
        val later = utcMillis(2026, 12, 16, 14)
        assertEquals(
            listOf("GEM-2027"),
            MeteorShowerCalendar.upcoming(later).filter { it.shower.code == "GEM" }.map { it.key }
        )
    }

    @Test
    fun `reminder is 19h local on the evening that starts the night of the peak`() {
        // Peak at 08:45 KST on Nov 18 belongs to the night that began on Nov 17.
        val morningPeak = utcMillis(2026, 11, 17, 23, 45)
        assertEquals(utcMillis(2026, 11, 17, 10), MeteorShowerCalendar.reminderMillis(morningPeak, seoul))

        // Peak at 23:00 KST on Dec 14 gets its reminder the same evening.
        val eveningPeak = utcMillis(2026, 12, 14, 14)
        assertEquals(utcMillis(2026, 12, 14, 10), MeteorShowerCalendar.reminderMillis(eveningPeak, seoul))
    }
}
