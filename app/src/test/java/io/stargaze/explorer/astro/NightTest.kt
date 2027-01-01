package io.stargaze.explorer.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

class NightTest {
    private val seoul = Site(37.5665, 126.9780)
    private val kst = ZoneId.of("Asia/Seoul")
    private fun at(text: String) = LocalDateTime.parse(text).atZone(kst).toInstant().toEpochMilli()
    private fun near(expected: String, actual: Long?, minutes: Long = 2) {
        assertNotNull(actual)
        assertTrue("$expected, off by ${(actual!! - at(expected)) / 60000.0} min", abs(actual - at(expected)) <= minutes * 60_000)
    }

    /** Korea Astronomy and Space Science Institute almanac for Seoul: sunset 17:24, sunrise 07:47 around New Year. */
    @Test
    fun `sunset and sunrise match the almanac`() {
        val night = Night.around(at("2026-01-01T21:00"), seoul)
        near("2026-01-01T17:24", night.sunset)
        near("2026-01-02T07:47", night.sunrise)
    }

    @Test
    fun `moments of a night come in order`() {
        val n = Night.around(at("2027-04-10T22:00"), seoul)
        val order = listOf(n.noon, n.sunset!!, n.starsOut!!, n.dark!!, n.dawn!!, n.starsGone!!, n.sunrise!!, n.nextNoon)
        assertEquals(order.sorted(), order)
    }

    @Test
    fun `after midnight the night is still the one that began yesterday`() {
        val late = Night.around(at("2027-04-11T02:00"), seoul)
        val evening = Night.around(at("2027-04-10T22:00"), seoul)
        assertEquals(evening.sunset, late.sunset)
    }

    @Test
    fun `in the morning and afternoon the coming night is used`() {
        for (t in listOf("2027-04-10T09:00", "2027-04-10T15:00")) near("2027-04-10T19:03", Night.around(at(t), seoul).sunset, 3)
    }

    @Test
    fun `from the morning twilight on the coming night is the next one`() {
        // Sunrise is 07:47 and the stars fade around 07:05.
        near("2026-01-01T17:24", Night.coming(at("2026-01-02T06:30"), seoul).sunset)
        near("2026-01-02T17:25", Night.coming(at("2026-01-02T07:20"), seoul).sunset)
        near("2026-01-02T17:25", Night.coming(at("2026-01-02T12:30"), seoul).sunset)
    }

    @Test
    fun `a polar night is starry all day`() {
        val n = Night.around(at("2026-12-21T22:00"), Site(78.2, 15.6))
        assertTrue(n.alwaysDark); assertEquals(n.noon..n.nextNoon, n.starry); assertNotNull(n.showingJ2000(Equatorial(84.0, 46.0).toVec(), 20.0))
        assertTrue(!Night.around(at("2027-06-21T22:00"), Site(78.2, 15.6)).alwaysDark)
    }

    @Test
    fun `a polar summer has no sunset`() {
        val n = Night.around(at("2027-06-21T22:00"), Site(78.2, 15.6))
        assertNull(n.sunset); assertNull(n.starsOut)
        assertNull(n.showing(Planet.JUPITER))
    }

    @Test
    fun `Orion stands due south in a January evening and is absent in June`() {
        val belt = Equatorial(84.05, -1.20).toVec()
        val january = Night.around(at("2027-01-10T22:00"), seoul).showingJ2000(belt)!!
        assertEquals(180.0, january.at.azimuth, 3.0)
        assertEquals(90 - 37.5665 - 1.2, january.at.altitude, 0.3)
        assertNull(Night.around(at("2027-06-15T22:00"), seoul).showingJ2000(belt))
    }

    @Test
    fun `directions read in plain words`() {
        assertEquals("남쪽", SkyWords.direction(180.0)); assertEquals("북쪽", SkyWords.direction(359.0)); assertEquals("북서쪽", SkyWords.direction(315.0))
        assertEquals("머리 위", SkyWords.place(Horizontal(120.0, 84.0)))
        assertEquals("동쪽 하늘 낮게", SkyWords.place(Horizontal(92.0, 12.0)))
    }
}
