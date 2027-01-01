package io.stargaze.explorer.astro

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

const val DEG = PI / 180.0

fun norm360(deg: Double): Double = deg - 360.0 * floor(deg / 360.0)

/** Signed smallest difference a-b in degrees, -180..180. */
fun angleDiff(a: Double, b: Double): Double = norm360(a - b + 180.0) - 180.0

/** A direction (or position) in some right-handed frame. */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = Vec3(x * k, y * k, z * k)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val length get() = sqrt(dot(this))
    fun unit(): Vec3 { val l = length; return if (l == 0.0) this else this * (1.0 / l) }

    /** Angle to [o] in degrees; atan2 keeps it accurate for tiny and near-180 angles. */
    fun angleTo(o: Vec3): Double = atan2(cross(o).length, dot(o)) / DEG

    companion object {
        /** Longitude-like and latitude-like angles in degrees to a unit vector (x toward 0, z to the pole). */
        fun ofAngles(lonDeg: Double, latDeg: Double): Vec3 {
            val c = cos(latDeg * DEG)
            return Vec3(c * cos(lonDeg * DEG), c * sin(lonDeg * DEG), sin(latDeg * DEG))
        }
    }
}

/** Row-major 3x3 rotation. */
class Mat3(val m: DoubleArray) {
    init { require(m.size == 9) }

    operator fun times(v: Vec3) = Vec3(
        m[0] * v.x + m[1] * v.y + m[2] * v.z,
        m[3] * v.x + m[4] * v.y + m[5] * v.z,
        m[6] * v.x + m[7] * v.y + m[8] * v.z,
    )

    operator fun times(o: Mat3): Mat3 {
        val r = DoubleArray(9)
        for (i in 0..2) for (j in 0..2) r[i * 3 + j] = (0..2).sumOf { m[i * 3 + it] * o.m[it * 3 + j] }
        return Mat3(r)
    }

    /** The inverse, because every matrix here is a rotation. */
    fun transposed() = Mat3(doubleArrayOf(m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8]))

    /** Column-major floats for glUniformMatrix3fv. */
    fun toGl(out: FloatArray = FloatArray(9)): FloatArray {
        for (r in 0..2) for (c in 0..2) out[c * 3 + r] = m[r * 3 + c].toFloat()
        return out
    }

    companion object {
        val IDENTITY = Mat3(doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))

        fun rows(a: Vec3, b: Vec3, c: Vec3) = Mat3(doubleArrayOf(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z))
    }
}

/** Right ascension and declination in degrees. */
data class Equatorial(val ra: Double, val dec: Double) {
    fun toVec() = Vec3.ofAngles(ra, dec)

    companion object {
        fun of(v: Vec3) = Equatorial(norm360(atan2(v.y, v.x) / DEG), atan2(v.z, hypot(v.x, v.y)) / DEG)
    }
}

/** Azimuth from north through east, and altitude above the horizon, in degrees. */
data class Horizontal(val azimuth: Double, val altitude: Double) {
    fun toVec(): Vec3 {
        val c = cos(altitude * DEG)
        return Vec3(c * sin(azimuth * DEG), c * cos(azimuth * DEG), sin(altitude * DEG))
    }

    companion object {
        /** From an east-north-up direction. */
        fun of(v: Vec3): Horizontal {
            val u = v.unit()
            return Horizontal(norm360(atan2(u.x, u.y) / DEG), asin(u.z.coerceIn(-1.0, 1.0)) / DEG)
        }
    }
}
