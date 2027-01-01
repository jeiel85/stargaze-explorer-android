package io.stargaze.explorer.astro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Checks the sky against published values: worked examples in Meeus, "Astronomical Algorithms"
 * (2nd ed.) and apparent positions from NASA JPL Horizons for Seoul City Hall
 * (126.978 E, 37.5665 N, airless), retrieved 2027-01-01.
 */
class SkyPositionTest {

    private val seoul = Site(37.5665, 126.978)

    private fun utc(y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0, s: Int = 0): Double {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, mo - 1, d, h, mi, s) }
        return SkyTime.julianDay(c.timeInMillis)
    }

    private val times = listOf(utc(2027, 1, 1, 12), utc(2027, 8, 12, 15), utc(2029, 3, 20, 20, 30))

    private fun assertNear(message: String, az: Double, alt: Double, v: Vec3, tolerance: Double) {
        val off = v.unit().angleTo(Horizontal(az, alt).toVec())
        assertTrue("$message is $off degrees off", off <= tolerance)
    }

    @Test
    fun `sidereal time matches Meeus example 12b`() {
        assertEquals(128.7378734, SkyTime.gmst(utc(1987, 4, 10, 19, 21)), 1e-5)
    }

    @Test
    fun `azimuth and altitude match Meeus example 13b`() {
        // Venus from the US Naval Observatory. Meeus counts azimuth from the south and uses apparent
        // sidereal time, so 68.0337 becomes 248.0337 and the last arcseconds may differ.
        val eq = Equatorial(347.3193375, -6.719892)
        val h = Horizontal.of(SkyFrame.equatorialToHorizontal(utc(1987, 4, 10, 19, 21), Site(38.921389, -77.065556)) * eq.toVec())
        assertEquals(248.0337, h.azimuth, 0.002)
        assertEquals(15.1249, h.altitude, 0.002)
    }

    @Test
    fun `precession matches Meeus example 21b`() {
        // Theta Persei with proper motion already applied, J2000 to 2028 Nov 13.19
        val p = Equatorial.of(SkyFrame.precession(2_462_088.69) * Equatorial(41.054063, 49.227750).toVec())
        assertEquals(41.547214, p.ra, 1e-4)
        assertEquals(49.348483, p.dec, 1e-4)
    }

    @Test
    fun `moon matches Meeus example 47a`() {
        val jd = 2_448_724.5 - SkyTime.DELTA_T_DAYS
        val (lon, lat, dist) = SolarSystem.moonEcliptic(jd)
        assertEquals(133.162655, lon, 0.01)
        assertEquals(-3.229126, lat, 0.005)
        assertEquals(368409.7, dist, 30.0)
        assertEquals(0.6786, SolarSystem.moon(jd).illuminated, 0.002)
    }

    @Test
    fun `sun and moon over Seoul match JPL Horizons`() {
        val sun = listOf(271.629249 to -41.935727, 348.762422 to -36.804411, 79.057788 to -13.537932)
        val moon = listOf(
            Triple(46.545521, -62.325291, 32.72329), Triple(219.685160, 12.328587, 81.12885), Triple(13.851630, -28.295657, 26.60998),
        )
        times.forEachIndexed { i, jd ->
            val m = SkyFrame.equatorialToHorizontal(jd, seoul)
            assertNear("Sun $i", sun[i].first, sun[i].second, m * SolarSystem.sun(jd).direction, 0.02)
            assertNear("Moon $i", moon[i].first, moon[i].second, m * SolarSystem.moonFrom(seoul, jd), 0.05)
            assertEquals(moon[i].third, SolarSystem.moon(jd).illuminated * 100, 0.6)
        }
    }

    @Test
    fun `planets over Seoul match JPL Horizons`() {
        // azimuth, altitude, magnitude at each of the three times
        val expected = mapOf(
            Planet.MERCURY to listOf(Triple(269.559073, -42.795260, -1.303), Triple(346.908150, -35.248144, -1.934), Triple(85.053265, -12.472158, -1.338)),
            Planet.VENUS to listOf(Triple(348.354618, -67.551600, -4.559), Triple(348.313420, -35.587916, -3.911), Triple(80.418209, -14.425629, -3.898)),
            Planet.MARS to listOf(Triple(65.762321, -12.224329, -0.181), Triple(281.804452, -25.511026, 1.271), Triple(254.967096, 19.363101, -1.343)),
            Planet.JUPITER to listOf(Triple(72.537808, -0.274061, -2.412), Triple(331.268256, -36.818909, -1.710), Triple(235.786837, 25.112792, -2.421)),
            Planet.SATURN to listOf(Triple(234.135441, 38.673939, 0.734), Triple(93.129150, 17.695085, 0.420), Triple(41.147076, -29.767557, 0.387)),
        )
        for ((planet, rows) in expected) times.forEachIndexed { i, jd ->
            val body = SolarSystem.planet(planet, jd)
            assertNear("$planet $i", rows[i].first, rows[i].second, SkyFrame.equatorialToHorizontal(jd, seoul) * body.direction, 0.2)
            assertEquals("$planet $i magnitude", rows[i].third, body.magnitude, 0.5)
        }
    }

    @Test
    fun `polaris stands due north at the height of the latitude`() {
        val polaris = Equatorial(37.954561, 89.264109).toVec()
        for (jd in times) {
            val h = Horizontal.of(SkyFrame.j2000ToHorizontal(jd, seoul) * polaris)
            assertEquals(seoul.latitude, h.altitude, 0.75)
            assertTrue(kotlin.math.abs(angleDiff(h.azimuth, 0.0)) < 1.0)
        }
    }

    @Test
    fun `galactic frame puts Sagittarius A star at the centre and the pole in Coma`() {
        val centre = Equatorial.of(SkyFrame.J2000_TO_GALACTIC * Equatorial(266.41684, -29.00781).toVec())
        assertTrue(kotlin.math.abs(angleDiff(centre.ra, 0.0)) < 0.1)
        assertEquals(0.0, centre.dec, 0.1)
        assertEquals(90.0, (SkyFrame.J2000_TO_GALACTIC * Equatorial(192.85948, 27.12825).toVec()).let { Equatorial.of(it).dec }, 0.01)
    }

    @Test
    fun `rotations keep lengths and invert by transposing`() {
        val m = SkyFrame.j2000ToHorizontal(times[0], seoul)
        val v = Vec3.ofAngles(123.0, -45.0)
        assertEquals(1.0, (m * v).length, 1e-9)
        assertEquals(0.0, (m.transposed() * (m * v)).angleTo(v), 1e-7)
    }
}
