package io.stargaze.explorer.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineRecommendationTest {

    @Test
    fun `unknown weather does not invent temperature or cloud cover`() {
        val text = StargazingAdvisor.buildOfflineRecommendation("테스트", null, null, month = 12)

        assertTrue(text.contains("알 수 없음"))
        assertTrue(text.contains("기온을 알 수 없습니다"))
        // The old fallback silently used 12°C / 15% and presented them as current values.
        assertFalse(text.contains("12.0°C"))
        assertFalse(text.contains("S (매우 훌륭함"))
    }

    @Test
    fun `known weather keeps score and temperature advice`() {
        val text = StargazingAdvisor.buildOfflineRecommendation("테스트", -3.0, 5.0, month = 1)

        assertTrue(text.contains("S+"))
        assertTrue(text.contains("-3.0°C"))
        assertTrue(text.contains("오리온자리"))
    }

    @Test
    fun `month boundaries map to the right season`() {
        assertTrue(StargazingAdvisor.buildOfflineRecommendation("x", 10.0, 50.0, 2).contains("(겨울)"))
        assertTrue(StargazingAdvisor.buildOfflineRecommendation("x", 10.0, 50.0, 3).contains("(봄)"))
        assertTrue(StargazingAdvisor.buildOfflineRecommendation("x", 10.0, 50.0, 8).contains("(여름)"))
        assertTrue(StargazingAdvisor.buildOfflineRecommendation("x", 10.0, 50.0, 11).contains("(가을)"))
        assertTrue(StargazingAdvisor.buildOfflineRecommendation("x", 10.0, 50.0, 12).contains("(겨울)"))
    }
}
