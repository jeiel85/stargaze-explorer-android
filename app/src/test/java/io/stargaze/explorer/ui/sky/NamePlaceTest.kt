package io.stargaze.explorer.ui.sky

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NamePlaceTest {
    private val star = Offset(300f, 300f); private val size = Size(78f, 18f)

    @Test
    fun `a name next to Betelgeuse stays off Orion's lines`() {
        // Arm, head, shoulder and belt, roughly as they stand in the south.
        val lines = listOf(Offset(270f, 262f), Offset(370f, 262f), Offset(405f, 312f), Offset(355f, 420f))
        val r = Rect(besideStar(star, size, 8f, lines).first(), size)
        for (l in lines) for (k in 0..100) assertTrue("$r $l", !r.contains(star + (l - star) * (k / 100f)))
        assertTrue(!r.contains(star))
    }

    @Test
    fun `with one line the name goes to the other side`() {
        assertEquals(Offset(300f - 8f - 78f, 291f), besideStar(star, size, 8f, listOf(Offset(500f, 300f))).first())
    }
}
