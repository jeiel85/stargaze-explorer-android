package io.stargaze.explorer.sky

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import io.stargaze.explorer.astro.Horizontal
import io.stargaze.explorer.astro.Mat3
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.astro.Vec3
import io.stargaze.explorer.astro.angleDiff
import io.stargaze.explorer.astro.norm360
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max

/**
 * Holds the clock, the camera and what the viewer is looking at. [step] is called once per frame on
 * the main thread and produces the next [picture].
 */
class SkyController {

    /** The moment on screen, or null to follow the real clock. */
    var chosenTime: Long? by mutableStateOf(null)
    /** True while the sky follows the way the device points. */
    var aiming by mutableStateOf(false)
        private set
    /** Vertical field of view in degrees. */
    var fov by mutableFloatStateOf(72f)
        private set
    /** Constellation in the middle of the view, or -1. */
    var focus by mutableIntStateOf(-1)
        private set
    /** Something the viewer tapped. */
    var picked: Mark? by mutableStateOf(null)
    /** Something the viewer asked to be led to while aiming. */
    var wanted: Mark? by mutableStateOf(null)
        private set
    /** Keeps one constellation drawn whatever the camera does, for its story page. */
    var pinned: Int? by mutableStateOf(null)
    /** Read while drawing only, so a new frame never recomposes. */
    var picture: SkyPicture? by mutableStateOf(null, neverEqualPolicy())
        private set

    private var azimuth = 180.0
    private var altitude = 24.0
    private var spinAz = 0.0
    private var spinAlt = 0.0
    private var goal: ((SkyMoment) -> Horizontal)? = null
    private var goalFov: Float? = null
    private var lastView: Mat3? = null
    private var blendFrom: Mat3? = null
    private var blend = 1.0
    private var moment: SkyMoment? = null
    private var drawn = 0f
    private var candidate = -1
    private var candidateFor = 0.0
    private var seconds = 0.0

    val isMoving get() = aiming || goal != null || blend < 1 || abs(spinAz) + abs(spinAlt) > 0.01 || drawn < 1f

    fun aim(on: Boolean) {
        if (on == aiming) return
        if (!on) lastView?.let { v -> Horizontal.of(Vec3(v.m[6], v.m[7], v.m[8])).let { azimuth = it.azimuth; altitude = it.altitude.coerceIn(-35.0, 89.0) } }
        aiming = on; goal = null; spinAz = 0.0; spinAlt = 0.0
        blendFrom = lastView; blend = 0.0
        if (on) goalFov = 72f
    }

    /** Moves the sky with the finger: a full-height drag turns the view by one field of view. */
    fun drag(dx: Float, dy: Float, height: Float) {
        if (aiming) aim(false)
        goal = null; goalFov = null
        val perPixel = fov / height
        azimuth = norm360(azimuth - dx * perPixel / max(cos(Math.toRadians(altitude)), 0.18))
        altitude = (altitude + dy * perPixel).coerceIn(-35.0, 89.5)
        spinAz = 0.0; spinAlt = 0.0
    }

    fun fling(vx: Float, vy: Float, height: Float) {
        if (aiming) return
        val perPixel = fov / height
        spinAz = -vx * perPixel / max(cos(Math.toRadians(altitude)), 0.18); spinAlt = (vy * perPixel).toDouble()
    }

    fun zoom(factor: Float) { goalFov = null; fov = (fov / factor).coerceIn(MIN_FOV, MAX_FOV) }

    /** Turns to a mark. [lift] moves it up from the middle by that share of the view height. */
    fun lookAt(mark: Mark, catalog: SkyCatalog, fov: Float? = null, lift: Float = 0f) {
        if (aiming) { wanted = mark; return }
        wanted = null; spinAz = 0.0; spinAlt = 0.0
        goalFov = fov?.coerceIn(MIN_FOV, MAX_FOV)
        val share = lift * (fov ?: this.fov)
        goal = { m -> Horizontal.of(mark.direction(m, catalog)).let { it.copy(altitude = (it.altitude - share).coerceIn(-35.0, 89.0)) } }
    }

    fun lookToward(azimuth: Double, altitude: Double, fov: Float) {
        if (aiming) aim(false)
        goalFov = fov; goal = { Horizontal(azimuth, altitude) }
    }

    fun stopSeeking() { wanted = null }

    fun step(dt: Double, now: Long, site: Site, pose: SkyPose?, aspect: Double, catalog: SkyCatalog, glow: Float, red: Boolean): SkyPicture {
        seconds = (seconds + dt) % 3600.0
        val millis = chosenTime ?: now
        val m = moment?.takeIf { it.site == site && abs(it.millis - millis) < 400 } ?: SkyMoment(millis, site).also { moment = it }

        goalFov?.let { g -> fov += (g - fov) * (1 - exp(-dt * 4.0)).toFloat(); if (abs(g - fov) < 0.1f) { fov = g; goalFov = null } }
        val target = pose?.view?.takeIf { aiming } ?: run { if (aiming) lastView else null } ?: handView(dt, m)
        val from = blendFrom
        val view = if (from != null && blend < 1) {
            blend += dt / 0.5
            mix(from, target, smooth(blend.coerceAtMost(1.0))).also { if (blend >= 1) blendFrom = null }
        } else target
        lastView = view
        val camera = SkyCamera(view, fov.toDouble(), aspect)

        updateFocus(dt, camera, m, catalog)
        wanted?.let { w -> if (aiming && w.direction(m, catalog).angleTo(camera.forward) < 5) { picked = w.takeIf { it !is Mark.Figure }; wanted = null } }
        // By day there are no stars for the lines to join, so only the figure being looked at keeps its lines.
        val rest = 0.30f * (1 - ((m.sunAltitude + 9) / 8).coerceIn(0.0, 1.0)).toFloat()
        return SkyPicture(camera, m, seconds.toFloat(), glow, focus, smooth(drawn.toDouble()).toFloat(), rest, red).also { picture = it }
    }

    private fun handView(dt: Double, m: SkyMoment): Mat3 {
        val g = goal?.invoke(m)
        if (g != null) {
            val k = 1 - exp(-dt * 3.4)
            val da = angleDiff(g.azimuth, azimuth); val dh = g.altitude - altitude
            azimuth = norm360(azimuth + da * k); altitude += dh * k
            if (abs(da) < 0.05 && abs(dh) < 0.05) goal = null
        } else {
            azimuth = norm360(azimuth + spinAz * dt); altitude = (altitude + spinAlt * dt).coerceIn(-35.0, 89.5)
            val decay = exp(-dt * 3.6); spinAz *= decay; spinAlt *= decay
        }
        return SkyCamera.level(azimuth, altitude)
    }

    private fun updateFocus(dt: Double, camera: SkyCamera, m: SkyMoment, catalog: SkyCatalog) {
        val pin = pinned
        val found = pin ?: run {
            if (camera.forward.z < -0.02) -1
            else catalog.nearest(m.fromJ2000.transposed() * camera.forward, (fov * 0.12).coerceIn(3.5, 9.0))?.index ?: -1
        }
        if (found != candidate) { candidate = found; candidateFor = 0.0 } else candidateFor += dt
        // A short wait keeps the lines from flickering while the view sweeps past.
        if (candidate != focus && (pin != null || candidateFor > if (candidate < 0) 0.6 else 0.22)) { focus = candidate; drawn = 0f }
        if (drawn < 1f) drawn = (drawn + dt / 1.1).toFloat().coerceAtMost(1f)
    }

    companion object {
        const val MIN_FOV = 14f
        const val MAX_FOV = 100f

        private fun smooth(x: Double) = x * x * (3 - 2 * x)

        /** In between two views, kept square by rebuilding it from its forward and up directions. */
        internal fun mix(a: Mat3, b: Mat3, t: Double): Mat3 {
            fun row(i: Int) = Vec3(
                a.m[i * 3] + (b.m[i * 3] - a.m[i * 3]) * t, a.m[i * 3 + 1] + (b.m[i * 3 + 1] - a.m[i * 3 + 1]) * t, a.m[i * 3 + 2] + (b.m[i * 3 + 2] - a.m[i * 3 + 2]) * t,
            )
            val fwd = row(2); val up = row(1)
            if (fwd.length < 1e-3) return b
            val f = fwd.unit(); val right = f.cross(up)
            if (right.length < 1e-3) return b
            val r = right.unit()
            return Mat3.rows(r, r.cross(f), f)
        }
    }
}
