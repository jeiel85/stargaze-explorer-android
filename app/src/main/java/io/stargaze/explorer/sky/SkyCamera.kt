package io.stargaze.explorer.sky

import io.stargaze.explorer.astro.DEG
import io.stargaze.explorer.astro.Horizontal
import io.stargaze.explorer.astro.Mat3
import io.stargaze.explorer.astro.Vec3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** A point on the picture, -1..1 across and up, or null when behind the viewer. */
data class ScreenPoint(val x: Float, val y: Float)

/**
 * Where the viewer looks. [view] turns east-north-up into camera space (x right, y up, z forward).
 * The picture is stereographic, which keeps star patterns in shape at the edge of a wide view.
 */
class SkyCamera(val view: Mat3, val fov: Double, val aspect: Double) {
    val halfHeight = 2 * tan(fov * DEG / 4)
    val halfWidth = halfHeight * aspect

    val forward get() = Vec3(view.m[6], view.m[7], view.m[8])
    val looking get() = Horizontal.of(forward)

    fun project(horizontal: Vec3): ScreenPoint? {
        val c = view * horizontal
        if (c.z < -0.6) return null
        val k = 2 / (1 + c.z)
        return ScreenPoint((c.x * k / halfWidth).toFloat(), (c.y * k / halfHeight).toFloat())
    }

    /** The east-north-up direction under a point of the picture. */
    fun unproject(x: Float, y: Float): Vec3 {
        val px = x * halfWidth; val py = y * halfHeight
        val r = px * px + py * py
        val z = (4 - r) / (4 + r)
        return view.transposed() * Vec3(px * (1 + z) / 2, py * (1 + z) / 2, z)
    }

    companion object {
        /** A level view toward an azimuth and altitude. */
        fun level(azimuth: Double, altitude: Double): Mat3 {
            val a = azimuth * DEG
            val fwd = Horizontal(azimuth, altitude).toVec()
            val right = Vec3(cos(a), -sin(a), 0.0)
            return Mat3.rows(right, right.cross(fwd), fwd)
        }
    }
}
