package io.stargaze.explorer.sky

import android.view.Surface
import io.stargaze.explorer.astro.Horizontal
import io.stargaze.explorer.astro.Mat3
import io.stargaze.explorer.astro.Vec3
import io.stargaze.explorer.astro.angleDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class SkyCameraTest {

    @Test
    fun `looking south puts west on the right and the zenith above`() {
        val cam = SkyCamera(SkyCamera.level(180.0, 30.0), 70.0, 0.5)
        assertEquals(180.0, cam.looking.azimuth, 1e-6); assertEquals(30.0, cam.looking.altitude, 1e-6)
        assertTrue(cam.project(Horizontal(190.0, 30.0).toVec())!!.x > 0)
        assertTrue(cam.project(Horizontal(180.0, 45.0).toVec())!!.y > 0)
        val middle = cam.project(Horizontal(180.0, 30.0).toVec())!!
        assertEquals(0f, middle.x, 1e-6f); assertEquals(0f, middle.y, 1e-6f)
    }

    @Test
    fun `the edge of the picture is half the field of view away`() {
        val cam = SkyCamera(SkyCamera.level(40.0, 10.0), 60.0, 0.5)
        assertEquals(1f, cam.project(Horizontal(40.0, 40.0).toVec())!!.y, 1e-5f)
    }

    @Test
    fun `a point can be taken to the screen and back`() {
        val cam = SkyCamera(SkyCamera.level(250.0, 62.0), 85.0, 0.6)
        for ((x, y) in listOf(0.2f to -0.7f, -0.9f to 0.9f, 0f to 0f)) {
            val p = cam.project(cam.unproject(x, y))!!
            assertEquals(x, p.x, 1e-5f); assertEquals(y, p.y, 1e-5f)
        }
    }

    /** Android's matrix for a device whose back points to [azimuth] and [altitude], held upright. */
    private fun device(azimuth: Double, altitude: Double): FloatArray {
        val v = SkyCamera.level(azimuth, altitude)
        // Device x is the viewer's right, y is up, z comes out of the screen toward the viewer.
        return floatArrayOf(
            v.m[0].toFloat(), v.m[3].toFloat(), -v.m[6].toFloat(),
            v.m[1].toFloat(), v.m[4].toFloat(), -v.m[7].toFloat(),
            v.m[2].toFloat(), v.m[5].toFloat(), -v.m[8].toFloat(),
        )
    }

    @Test
    fun `a device held upright looks where its back points`() {
        for ((az, alt) in listOf(0.0 to 0.0, 135.0 to 40.0, 300.0 to 75.0)) {
            val cam = SkyCamera(SkyPose.viewOf(device(az, alt), Surface.ROTATION_0, 0.0), 70.0, 0.5)
            assertEquals(0.0, angleDiff(az, cam.looking.azimuth), 1e-3); assertEquals(alt, cam.looking.altitude, 1e-3)
        }
    }

    /** In Seoul magnetic north lies about 9 degrees west, so a compass reading of 9 means true north. */
    @Test
    fun `magnetic north is corrected to true north`() {
        val cam = SkyCamera(SkyPose.viewOf(device(9.0, 20.0), Surface.ROTATION_0, -9.0), 70.0, 0.5)
        assertEquals(0.0, angleDiff(0.0, cam.looking.azimuth), 1e-3)
    }

    @Test
    fun `turning the device sideways keeps the horizon level on screen`() {
        // Device turned 90 degrees counterclockwise: its x axis points up, its y axis to the viewer's left.
        val v = SkyCamera.level(180.0, 20.0); fun row(i: Int) = Vec3(v.m[i * 3], v.m[i * 3 + 1], v.m[i * 3 + 2])
        val x = row(1); val y = row(0) * -1.0; val z = row(2) * -1.0
        val r = floatArrayOf(x.x.toFloat(), y.x.toFloat(), z.x.toFloat(), x.y.toFloat(), y.y.toFloat(), z.y.toFloat(), x.z.toFloat(), y.z.toFloat(), z.z.toFloat())
        val cam = SkyCamera(SkyPose.viewOf(r, Surface.ROTATION_90, 0.0), 70.0, 1.6)
        assertTrue(cam.project(Horizontal(200.0, 20.0).toVec())!!.x > 0.1f)
        assertTrue(cam.project(Horizontal(180.0, 40.0).toVec())!!.y > 0.1f)
    }

    @Test
    fun `smoothing holds still against trembling and follows a sweep`() {
        fun yaw(deg: Double) = doubleArrayOf(cos(Math.toRadians(deg / 2)), 0.0, 0.0, sin(Math.toRadians(deg / 2)))
        fun angle(q: DoubleArray) = Math.toDegrees(2 * kotlin.math.atan2(q[3], q[0]))
        assertTrue(angle(SkyPose.blend(yaw(0.0), yaw(0.3), 0.02)) < 0.06)
        var q = yaw(0.0); repeat(20) { q = SkyPose.blend(q, yaw(60.0), 0.02) }
        assertEquals(60.0, angle(q), 3.0)
    }

    @Test
    fun `views in between stay square and end where they should`() {
        val a = SkyCamera.level(10.0, 5.0); val b = SkyCamera.level(80.0, 60.0)
        for (t in listOf(0.0, 0.3, 1.0)) {
            val m = SkyController.mix(a, b, t); val p = m * m.transposed()
            for (i in 0..8) assertEquals(Mat3.IDENTITY.m[i], p.m[i], 1e-9)
        }
        assertEquals(80.0, SkyCamera(SkyController.mix(a, b, 1.0), 70.0, 1.0).looking.azimuth, 1e-6)
    }
}
