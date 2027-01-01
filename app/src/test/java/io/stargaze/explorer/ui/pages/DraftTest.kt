package io.stargaze.explorer.ui.pages

import androidx.compose.runtime.saveable.SaverScope
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.data.model.ObservationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftTest {
    private val seoul = Site(37.57, 126.98)
    private val draft = Draft(null, "오리온자리", 0, "종로구", seoul)

    @Test
    fun `an entry keeps the position it was started with only while the place name is unchanged`() {
        assertEquals(seoul, siteOf("종로구", draft))
        assertEquals(35.18, siteOf("부산", draft)!!.latitude, 0.1); assertEquals(129.08, siteOf("부산", draft)!!.longitude, 0.1)
        assertEquals(37.6, siteOf("강릉 안반데기", draft)!!.latitude, 0.1)
        assertNull("no position is better than a wrong one", siteOf("할머니 댁 마당", draft))
    }

    @Test
    fun `editing an entry moves its position only with its place`() {
        val log = ObservationLog(constellationName = "오리온자리", date = "2027-01-09", time = "22:06", location = "강릉 안반데기", notes = "", rating = 4f, weather = "맑음", photoUri = null, latitude = 37.62, longitude = 128.74)
        fun edited(entry: ObservationLog, location: String) = entry.copy(location = location).seenFrom(siteOf(location, draftOf(entry)))
        edited(log, "강릉 안반데기").let { assertEquals(37.62, it.latitude!!, 0.0); assertEquals(128.74, it.longitude!!, 0.0) }
        edited(log, "부산").let { assertEquals(35.18, it.latitude!!, 0.1); assertEquals(129.08, it.longitude!!, 0.1) }
        edited(log, "할머니 댁 마당").let { assertNull(it.latitude); assertNull(it.longitude) }
        // Entries from before 2.0 have no position and do not gain a guessed one by being edited.
        edited(log.copy(latitude = null, longitude = null), "강릉 안반데기").let { assertNull(it.latitude); assertNull(it.longitude) }
    }

    @Test
    fun `a draft comes back whole after the process dies`() {
        val log = ObservationLog(7, "오리온자리", "2027-01-09", "22:06", "강릉 안반데기", "삼태성", 4f, "맑음", "a.jpg", false, "별지기", 1799500000000L, 37.62, 128.74)
        for (d in listOf(draft, draft.copy(site = null), draftOf(log), draftOf(log.copy(photoUri = null, latitude = null, longitude = null)))) {
            val kept = with(DraftSaver) { SaverScope { true }.save(d) }!!
            assertTrue(kept.all { it == null || it is String || it is Number || it is Boolean })
            assertEquals(d, DraftSaver.restore(kept))
        }
        assertNull(with(DraftSaver) { SaverScope { true }.save(null) })
    }
}
