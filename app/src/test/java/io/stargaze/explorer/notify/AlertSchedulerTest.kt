package io.stargaze.explorer.notify

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AlertSchedulerTest {

    private val seoul = TimeZone.getTimeZone("Asia/Seoul")

    private fun seoulMillis(day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(seoul).apply {
            clear()
            set(2026, Calendar.DECEMBER, day, hour, minute, 0)
        }.timeInMillis

    private val minute = 60_000L
    private val hour = 60 * minute

    @Test
    fun `hour later today is reached today`() {
        val now = seoulMillis(26, 21, 30)
        assertEquals(30 * minute, AlertScheduler.millisUntilNextHour(now, 22, seoul))
    }

    @Test
    fun `hour that already passed today is scheduled for tomorrow`() {
        val now = seoulMillis(26, 21, 30)
        assertEquals(23 * hour + 30 * minute, AlertScheduler.millisUntilNextHour(now, 21, seoul))
    }

    @Test
    fun `exactly on the hour waits a full day instead of firing twice`() {
        val now = seoulMillis(26, 22, 0)
        assertEquals(24 * hour, AlertScheduler.millisUntilNextHour(now, 22, seoul))
    }

    @Test
    fun `the device time zone decides what tonight means`() {
        // 21:30 in Seoul is 12:30 UTC: for a UTC clock 22h is 9.5 hours away, not 30 minutes.
        val now = seoulMillis(26, 21, 30)
        assertEquals(9 * hour + 30 * minute, AlertScheduler.millisUntilNextHour(now, 22, TimeZone.getTimeZone("UTC")))
    }
}
