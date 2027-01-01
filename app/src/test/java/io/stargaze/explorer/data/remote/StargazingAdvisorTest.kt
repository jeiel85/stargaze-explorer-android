package io.stargaze.explorer.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StargazingAdvisorTest {

    @Test
    fun `night reminder is sent only for a clear sky`() {
        assertNotNull(StargazingAdvisor.goodNightMessage("안반데기", cloudCover = 30.0, temperature = 2.0))
        assertNull(StargazingAdvisor.goodNightMessage("안반데기", cloudCover = 31.0, temperature = 2.0))
    }

    @Test
    fun `night reminder is not sent when the weather is unknown`() {
        assertNull(StargazingAdvisor.goodNightMessage("안반데기", cloudCover = null, temperature = null))
    }

    @Test
    fun `night reminder reports the measured values`() {
        val (title, body) = StargazingAdvisor.goodNightMessage("안반데기", cloudCover = 12.0, temperature = -1.5)!!

        assertEquals("오늘 밤은 별 보기 좋아요", title)
        assertTrue(body.contains("안반데기"))
        assertTrue(body.contains("구름 12%"))
        assertTrue(body.contains("-1.5°C"))
    }

    @Test
    fun `a reminder delayed into the morning or daytime is dropped`() {
        assertTrue(StargazingAdvisor.isNightReminderHour(18))
        assertTrue(StargazingAdvisor.isNightReminderHour(23))
        assertTrue(StargazingAdvisor.isNightReminderHour(2))
        assertFalse(StargazingAdvisor.isNightReminderHour(3))
        assertFalse(StargazingAdvisor.isNightReminderHour(9))
        assertFalse(StargazingAdvisor.isNightReminderHour(16))
    }

    @Test
    fun `coordinates sent to the weather service are rounded to two decimals`() {
        assertEquals(37.63, roundCoordinate(37.62561), 1e-9)
        assertEquals(128.99, roundCoordinate(128.9881), 1e-9)
        assertEquals(-122.42, roundCoordinate(-122.4194), 1e-9)
    }
}
