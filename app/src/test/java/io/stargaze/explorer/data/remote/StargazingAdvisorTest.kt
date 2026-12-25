package io.stargaze.explorer.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StargazingAdvisorTest {

    @Test
    fun `tip is labelled as rule based and never as AI`() {
        val text = StargazingAdvisor.buildOfflineRecommendation("안반데기", 3.0, 10.0, month = 12)

        assertTrue(text.contains("규칙 기반"))
        assertFalse(text.contains("인공지능"))
        assertFalse(text.contains("AI"))
        assertFalse(text.contains("Gemini"))
    }

    @Test
    fun `upcoming shower lines are appended only when given`() {
        val without = StargazingAdvisor.buildOfflineRecommendation("x", 3.0, 10.0, month = 12)
        val with = StargazingAdvisor.buildOfflineRecommendation(
            "x", 3.0, 10.0, month = 12, eventLines = listOf("사분의자리 유성우 (2027년 1월 4일 12시쯤 극대)")
        )

        assertFalse(without.contains("가까운 유성우"))
        assertTrue(with.contains("가까운 유성우: 사분의자리 유성우"))
    }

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

        assertEquals("오늘 밤은 별 보기 좋습니다", title)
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
