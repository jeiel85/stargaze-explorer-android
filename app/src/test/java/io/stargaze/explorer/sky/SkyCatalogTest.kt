package io.stargaze.explorer.sky

import io.stargaze.explorer.astro.Equatorial
import io.stargaze.explorer.astro.Horizontal
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.data.astro.MeteorShowerCalendar
import io.stargaze.explorer.ui.Tonight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/** Reads the shipped star files, so a bad build of them fails here. */
class SkyCatalogTest {
    private fun at(text: String) = LocalDateTime.parse(text).atZone(ZoneId.of("Asia/Seoul")).toInstant().toEpochMilli()

    private fun named(korean: String) = CATALOG.names.single { it.korean == korean }.star

    @Test
    fun `all 88 constellations are drawn with real stars`() {
        assertEquals(88, CATALOG.constellations.size); assertEquals(88, CATALOG.constellations.map { it.id }.toSet().size)
        for (c in CATALOG.constellations) {
            assertTrue(c.korean, c.korean.endsWith("자리")); assertTrue(c.korean, c.about.length > 10); assertTrue(c.korean, c.stars.size >= 2)
            for (i in c.segments.indices step 2) {
                val length = CATALOG.direction(c.segments[i]).angleTo(CATALOG.direction(c.segments[i + 1]))
                assertTrue("${c.korean} line of $length degrees", length in 0.05..27.0)
            }
        }
    }

    @Test
    fun `the naked-eye sky is complete and sorted by brightness`() {
        assertTrue("${CATALOG.size} stars", CATALOG.size in 7_500..10_500)
        for (i in 1 until CATALOG.size) assertTrue(CATALOG.magnitudes[i] >= CATALOG.magnitudes[i - 1])
        // About 50 stars are brighter than magnitude 2 and about 170 brighter than 3.
        assertTrue("${CATALOG.magnitudes.count { it < 2f }}", CATALOG.magnitudes.count { it < 2f } in 44..56)
        assertTrue("${CATALOG.magnitudes.count { it < 3f }}", CATALOG.magnitudes.count { it < 3f } in 155..195)
        for (i in 0 until CATALOG.size) assertEquals(1.0, CATALOG.direction(i).length, 1e-5)
    }

    /** Positions from the SIMBAD-style J2000 values printed in every star atlas. */
    @Test
    fun `famous stars stand where atlases put them`() {
        val expected = mapOf(
            "시리우스" to Triple(101.287, -16.716, -1.46), "베가" to Triple(279.235, 38.784, 0.03), "아르크투루스" to Triple(213.915, 19.182, -0.05), "베텔게우스" to Triple(88.793, 7.407, 0.5),
            "안타레스" to Triple(247.352, -26.432, 1.0), "폴라리스" to Triple(37.955, 89.264, 2.0), "카노푸스" to Triple(95.988, -52.696, -0.74), "알타이르" to Triple(297.696, 8.868, 0.77),
            "레굴루스" to Triple(152.093, 11.967, 1.4), "데네브" to Triple(310.358, 45.280, 1.25), "포말하우트" to Triple(344.413, -29.622, 1.16), "스피카" to Triple(201.298, -11.161, 1.0),
        )
        for ((name, want) in expected) {
            val s = named(name)
            assertEquals(name, 0.0, CATALOG.direction(s).angleTo(Equatorial(want.first, want.second).toVec()), 0.03)
            assertEquals(name, want.third, CATALOG.magnitudes[s].toDouble(), 0.35)
        }
        assertTrue("red", CATALOG.colours[named("안타레스")] > 1.4f); assertTrue("blue", CATALOG.colours[named("스피카")] < 0f)
    }

    @Test
    fun `looking at a figure finds it`() {
        for (id in listOf("Ori", "UMa", "Cas", "Sco", "Peg", "Cyg", "Cru")) {
            val c = CATALOG[id]!!
            assertSame(c, CATALOG.nearest(CATALOG.direction(c.stars.first()) * 0.9 + CATALOG.direction(c.stars[1]) * 0.1, 8.0))
        }
        assertSame(CATALOG["Peg"], CATALOG.nearest(Equatorial(355.0, 21.0).toVec(), 9.0))     // empty middle of the square
    }

    @Test
    fun `names used in journals before 2_0 still find their constellation`() {
        for (name in listOf("오리온자리", "큰곰자리", "카시오페아자리", "황소자리", "사자자리", "백조자리", "전갈자리", "거문고자리", "독수리자리")) assertNotNull(name, CATALOG.named(name))
        assertEquals("Cas", CATALOG.named("카시오페아자리")!!.id); assertNull(CATALOG.named("없는자리"))
    }

    @Test
    fun `from Korea the southern cross never rises and the little bear never sets`() {
        assertFalse(CATALOG["Cru"]!!.rises(37.5)); assertTrue(CATALOG["Ori"]!!.rises(37.5)); assertTrue(CATALOG["UMi"]!!.neverSets(37.5)); assertFalse(CATALOG["Ori"]!!.neverSets(37.5))
    }

    /**
     * Worked out separately from Greenwich sidereal time and the printed J2000 place of Alnilam (05h36m12.8s, -01°12'07"),
     * carried to 2027 by precession: it crosses Seoul's meridian at 22:50, 51.25° up. The figure's middle follows minutes later.
     */
    @Test
    fun `Orion stands in the south on a January evening over Seoul`() {
        val m = SkyMoment(at("2027-01-10T22:50"), Site(37.5665, 126.978))
        val belt = Horizontal.of(m.horizontal(CATALOG.direction(named("알닐람"))))
        assertEquals(179.9, belt.azimuth, 0.5); assertEquals(51.25, belt.altitude, 0.1)
        val whole = Horizontal.of(m.horizontal(CATALOG["Ori"]!!.direction))
        assertEquals(180.0, whole.azimuth, 5.0); assertEquals(57.0, whole.altitude, 6.0)
    }

    @Test
    fun `a winter night offers Orion and a summer night the scorpion`() {
        val seoul = Site(37.5665, 126.978)
        fun ids(t: String) = Tonight.plan(at(t), seoul, CATALOG, MeteorShowerCalendar.upcoming(at(t))).figures.map { it.first.id }
        val winter = ids("2027-01-10T20:00"); val summer = ids("2027-07-10T21:00")
        assertTrue("$winter", "Ori" in winter && "Cyg" !in winter); assertTrue("$summer", "Lyr" in summer && "Ori" !in summer)
    }

    private companion object {
        val CATALOG: SkyCatalog by lazy { File("src/main/assets/sky").let { SkyCatalog.parse(File(it, "stars.bin").inputStream(), File(it, "figures.txt").inputStream()) } }
    }
}
