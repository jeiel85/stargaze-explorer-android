package io.stargaze.explorer.sky

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import io.stargaze.explorer.astro.DEG
import io.stargaze.explorer.astro.Mat3
import io.stargaze.explorer.astro.Vec3
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Which way the back of the device points, from the fused rotation sensor.
 * North is corrected from magnetic to true, because star positions are measured from true north.
 */
class SkyPose(context: Context) : SensorEventListener {

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    /** False on devices without a compass and gyroscope; the sky is then moved by hand. */
    val available get() = sensor != null

    /** Display rotation, one of Surface.ROTATION_*. */
    @Volatile var displayRotation = Surface.ROTATION_0
    @Volatile private var declination = 0.0

    /** Latest view matrix, or null before the first reading. */
    @Volatile var view: Mat3? = null
        private set

    /** True when the compass asks to be recalibrated. */
    @Volatile var needsCalibration = false
        private set

    private val r = FloatArray(9)
    private val q = FloatArray(4)
    private var smooth: DoubleArray? = null
    private var lastNanos = 0L

    fun setSite(latitude: Double, longitude: Double, millis: Long) {
        declination = GeomagneticField(latitude.toFloat(), longitude.toFloat(), 0f, millis).declination.toDouble()
    }

    fun start() {
        smooth = null; view = null; lastNanos = 0L
        sensor?.let { manager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() { manager?.unregisterListener(this); view = null }

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getQuaternionFromVector(q, e.values)
        val now = doubleArrayOf(q[0].toDouble(), q[1].toDouble(), q[2].toDouble(), q[3].toDouble())
        val dt = if (lastNanos == 0L) 1.0 else ((e.timestamp - lastNanos) / 1e9).coerceIn(0.0, 1.0)
        lastNanos = e.timestamp
        val s = smooth?.let { blend(it, now, dt) } ?: now
        smooth = s
        SensorManager.getRotationMatrixFromVector(r, floatArrayOf(s[1].toFloat(), s[2].toFloat(), s[3].toFloat(), s[0].toFloat()))
        view = viewOf(r, displayRotation, declination)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_ROTATION_VECTOR) needsCalibration = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE || accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
    }

    companion object {
        /** Holds still when the hand trembles and keeps up when it sweeps. */
        internal fun blend(from: DoubleArray, to: DoubleArray, seconds: Double): DoubleArray {
            val dot = from.indices.sumOf { from[it] * to[it] }
            val sign = if (dot < 0) -1.0 else 1.0
            val turn = 2 * kotlin.math.acos((dot * sign).coerceIn(-1.0, 1.0)) / DEG
            val speed = 5.0 + 9.0 * turn
            val k = 1 - exp(-seconds * speed)
            val out = DoubleArray(4) { from[it] + (to[it] * sign - from[it]) * k }
            val len = kotlin.math.sqrt(out.sumOf { it * it })
            return DoubleArray(4) { out[it] / len }
        }

        /**
         * Device-to-world rotation [r] (row major, magnetic east-north-up as Android defines it) to the
         * view matrix for a viewer looking through the back of the device.
         */
        internal fun viewOf(r: FloatArray, displayRotation: Int, declinationDeg: Double): Mat3 {
            // Columns of r are the device axes in world coordinates.
            fun axis(c: Int) = Vec3(r[c].toDouble(), r[3 + c].toDouble(), r[6 + c].toDouble())
            val dx = axis(0); val dy = axis(1); val dz = axis(2)
            val (right, up) = when (displayRotation) {
                Surface.ROTATION_90 -> dy * -1.0 to dx
                Surface.ROTATION_180 -> dx * -1.0 to dy * -1.0
                Surface.ROTATION_270 -> dy to dx * -1.0
                else -> dx to dy
            }
            // Magnetic north lies declination degrees east of true north, so turn everything that far east.
            val c = cos(declinationDeg * DEG); val s = sin(declinationDeg * DEG)
            fun turn(v: Vec3) = Vec3(v.x * c + v.y * s, -v.x * s + v.y * c, v.z)
            return Mat3.rows(turn(right), turn(up), turn(dz * -1.0))
        }
    }
}
