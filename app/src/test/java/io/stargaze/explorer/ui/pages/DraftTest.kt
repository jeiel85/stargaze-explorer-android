package io.stargaze.explorer.ui.pages

import io.stargaze.explorer.astro.Site
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
