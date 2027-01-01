package io.stargaze.explorer.sky

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.util.Log
import io.stargaze.explorer.R
import io.stargaze.explorer.astro.DEG
import io.stargaze.explorer.astro.SolarSystem
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.pow

/** Everything one picture needs. Built on the main thread and handed over whole. */
class SkyPicture(
    val camera: SkyCamera,
    val moment: SkyMoment,
    val seconds: Float,
    /** Light of nearby towns, 0 mountain top .. 1 city centre. */
    val glow: Float,
    /** Constellation under the crosshair, or -1. */
    val focus: Int,
    /** 0..1, how far the lines of [focus] have been drawn. */
    val drawn: Float,
    /** Opacity of the other figures. */
    val rest: Float,
    val red: Boolean,
)

/** Draws the sky with the shaders in assets/sky. tools/sky/preview.py draws the same thing on a PC. */
class SkyRenderer(private val context: Context, private val catalog: SkyCatalog, private val density: Float) : GLSurfaceView.Renderer {

    @Volatile var picture: SkyPicture? = null
    /** Called once on the GL thread after the first complete picture. */
    @Volatile var onFirstPicture: (() -> Unit)? = null

    private class Program(val id: Int) {
        private val places = HashMap<String, Int>()
        fun at(name: String) = places.getOrPut(name) { glGetUniformLocation(id, name) }
    }

    private lateinit var sky: Program
    private lateinit var copy: Program
    private lateinit var star: Program
    private lateinit var line: Program
    private lateinit var moon: Program
    private var fullQuad = 0; private var card = 0; private var stars = 0; private var lines = 0; private var planets = 0
    private var lineVertices = 0
    private var milkyTexture = 0; private var moonTexture = 0
    private var target = 0; private var targetTexture = 0; private var targetW = 0; private var targetH = 0
    private var width = 1; private var height = 1
    private val m9 = FloatArray(9)
    private val planetData: FloatBuffer = floats(7 * 8)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        sky = program("sky.vert", "sky.frag"); copy = program("sky.vert", "copy.frag")
        star = program("star.vert", "star.frag"); line = program("line.vert", "line.frag"); moon = program("moon.vert", "moon.frag")
        fullQuad = buffer(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)); card = buffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        stars = buffer(starVertices(catalog))
        val ribbons = lineVertices(catalog); lines = buffer(ribbons); lineVertices = ribbons.size / LINE_FLOATS
        planets = IntArray(1).also { glGenBuffers(1, it, 0) }[0]
        milkyTexture = texture(R.drawable.milkyway, repeatX = true); moonTexture = texture(R.drawable.moon, repeatX = false)
        target = 0; targetW = 0
        glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = max(w, 1); height = max(h, 1); makeTarget() }

    /** The soft background is drawn small and enlarged; only stars and lines need every pixel. */
    private fun makeTarget() {
        val scale = (BACKGROUND_PIXELS / max(width, height)).coerceIn(0.4, 1.0)
        val w = max((width * scale).toInt(), 1); val h = max((height * scale).toInt(), 1)
        if (target != 0 && w == targetW && h == targetH) return
        if (target != 0) { glDeleteFramebuffers(1, intArrayOf(target), 0); glDeleteTextures(1, intArrayOf(targetTexture), 0) }
        targetW = w; targetH = h
        targetTexture = IntArray(1).also { glGenTextures(1, it, 0) }[0]
        glBindTexture(GL_TEXTURE_2D, targetTexture)
        // Ten bits per channel, because a night sky lives in the darkest steps.
        glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGB10_A2, w, h)
        filters(GL_CLAMP_TO_EDGE)
        target = IntArray(1).also { glGenFramebuffers(1, it, 0) }[0]
        glBindFramebuffer(GL_FRAMEBUFFER, target)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, targetTexture, 0)
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) Log.e(TAG, "Background target is incomplete")
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        val p = picture
        if (p == null) { glClearColor(0.01f, 0.015f, 0.03f, 1f); glClear(GL_COLOR_BUFFER_BIT); return }

        glDisable(GL_BLEND)
        glBindFramebuffer(GL_FRAMEBUFFER, target); glViewport(0, 0, targetW, targetH)
        use(sky, p)
        glUniformMatrix3fv(sky.at("uToGalactic"), 1, false, p.moment.toGalactic.toGl(m9), 0)
        glUniform1f(sky.at("uMilkyGain"), MILKY_GAIN)
        glUniform1f(sky.at("uTexel"), (2 * p.camera.halfHeight / targetH).toFloat())
        bind(milkyTexture, sky.at("uMilky"))
        attributes(fullQuad, 2, 2); glDrawArrays(GL_TRIANGLES, 0, 3)

        glBindFramebuffer(GL_FRAMEBUFFER, 0); glViewport(0, 0, width, height)
        use(copy, p); bind(targetTexture, copy.at("uPicture"))
        attributes(fullQuad, 2, 2); glDrawArrays(GL_TRIANGLES, 0, 3)

        glEnable(GL_BLEND); glBlendFunc(GL_ONE, GL_ONE)
        use(line, p)
        glUniformMatrix3fv(line.at("uToHorizon"), 1, false, p.moment.fromJ2000.toGl(m9), 0)
        glUniform2f(line.at("uView2"), width.toFloat(), height.toFloat())
        glUniform1f(line.at("uWidth"), 1.25f * density); glUniform1f(line.at("uFocus"), p.focus.toFloat())
        glUniform1f(line.at("uDrawn"), p.drawn); glUniform1f(line.at("uRest"), p.rest)
        attributes(lines, LINE_FLOATS, 3, 3, 4); glDrawArrays(GL_TRIANGLES, 0, lineVertices)

        use(star, p)
        val limit = limit(p)
        glUniform1f(star.at("uLimit"), limit); glUniform1f(star.at("uPixels"), density)
        glUniform1f(star.at("uZoom"), (70.0 / p.camera.fov).pow(0.35).toFloat())
        glUniformMatrix3fv(star.at("uToHorizon"), 1, false, p.moment.fromJ2000.toGl(m9), 0)
        attributes(stars, 7, 3, 4); glDrawArrays(GL_POINTS, 0, catalog.size)

        // Planets are already in the horizon frame, so their rotation is the identity.
        planetData.clear()
        for ((planet, at) in p.moment.planets) {
            val (v, body) = at; val c = planet.color
            planetData.put(v.x.toFloat()).put(v.y.toFloat()).put(v.z.toFloat())
                .put((c shr 16 and 255) / 255f).put((c shr 8 and 255) / 255f).put((c and 255) / 255f).put((body.magnitude.toFloat() + 2f) / 10f)
        }
        planetData.flip()
        glBindBuffer(GL_ARRAY_BUFFER, planets); glBufferData(GL_ARRAY_BUFFER, planetData.remaining() * 4, planetData, GL_STREAM_DRAW)
        glUniformMatrix3fv(star.at("uToHorizon"), 1, false, IDENTITY, 0)
        attributes(planets, 7, 3, 4); glDrawArrays(GL_POINTS, 0, planetData.remaining() / 7)

        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        use(moon, p)
        glUniform1f(moon.at("uRadius"), moonRadius(p).toFloat())
        val n = p.moment.northPole; glUniform3f(moon.at("uNorth"), n.x.toFloat(), n.y.toFloat(), n.z.toFloat())
        val s = (p.moment.sun * SUN_TO_MOON_DISTANCE - p.moment.moon).unit(); glUniform3f(moon.at("uSunFromMoon"), s.x.toFloat(), s.y.toFloat(), s.z.toFloat())
        bind(moonTexture, moon.at("uDisc"))
        attributes(card, 2, 2); glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)

        onFirstPicture?.let { onFirstPicture = null; it() }
    }

    private fun use(prog: Program, p: SkyPicture) {
        glUseProgram(prog.id)
        glUniformMatrix3fv(prog.at("uView"), 1, false, p.camera.view.toGl(m9), 0)
        glUniform2f(prog.at("uHalf"), p.camera.halfWidth.toFloat(), p.camera.halfHeight.toFloat())
        val s = p.moment.sun; glUniform3f(prog.at("uSun"), s.x.toFloat(), s.y.toFloat(), s.z.toFloat())
        val m = p.moment.moon; glUniform3f(prog.at("uMoon"), m.x.toFloat(), m.y.toFloat(), m.z.toFloat())
        glUniform1f(prog.at("uMoonLit"), p.moment.moonState.illuminated.toFloat())
        glUniform1f(prog.at("uGlow"), p.glow); glUniform1f(prog.at("uTime"), p.seconds); glUniform1f(prog.at("uRed"), if (p.red) 1f else 0f)
    }

    private fun bind(texture: Int, place: Int) { glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, texture); glUniform1i(place, 0) }

    private fun attributes(buffer: Int, stride: Int, vararg sizes: Int) {
        glBindBuffer(GL_ARRAY_BUFFER, buffer)
        var o = 0
        for (i in 0 until 4) if (i < sizes.size) {
            glEnableVertexAttribArray(i); glVertexAttribPointer(i, sizes[i], GL_FLOAT, false, stride * 4, o * 4); o += sizes[i]
        } else glDisableVertexAttribArray(i)
    }

    private fun program(vert: String, frag: String): Program {
        fun shader(type: Int, name: String): Int {
            fun read(n: String) = context.assets.open("sky/$n").bufferedReader().use { it.readText() }
            val s = glCreateShader(type)
            glShaderSource(s, "#version 300 es\nprecision highp float;\n" + read("common.glsl") + read(name)); glCompileShader(s)
            val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "$name: ${glGetShaderInfoLog(s)}" }
            return s
        }
        val id = glCreateProgram()
        glAttachShader(id, shader(GL_VERTEX_SHADER, vert)); glAttachShader(id, shader(GL_FRAGMENT_SHADER, frag)); glLinkProgram(id)
        val ok = IntArray(1); glGetProgramiv(id, GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "$vert+$frag: ${glGetProgramInfoLog(id)}" }
        return Program(id)
    }

    private fun texture(resource: Int, repeatX: Boolean): Int {
        val bitmap = BitmapFactory.decodeResource(context.resources, resource, BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 })
        val id = IntArray(1).also { glGenTextures(1, it, 0) }[0]
        glBindTexture(GL_TEXTURE_2D, id); GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0); bitmap.recycle()
        filters(GL_CLAMP_TO_EDGE)
        if (repeatX) glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_REPEAT)
        return id
    }

    private fun filters(wrap: Int) {
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap); glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap)
    }

    private fun buffer(data: FloatArray): Int {
        val id = IntArray(1).also { glGenBuffers(1, it, 0) }[0]
        glBindBuffer(GL_ARRAY_BUFFER, id); glBufferData(GL_ARRAY_BUFFER, data.size * 4, floats(data.size).put(data).apply { flip() }, GL_STATIC_DRAW)
        return id
    }

    companion object {
        private const val TAG = "SkyRenderer"
        private const val LINE_FLOATS = 10
        /** Longer side of the background. Ridges stay sharp enough at this size on a tablet. */
        private const val BACKGROUND_PIXELS = 1400.0
        private const val MILKY_GAIN = 0.30f
        private const val SUN_TO_MOON_DISTANCE = 389.2
        private val IDENTITY = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

        private fun floats(n: Int): FloatBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

        /**
         * Faintest star drawn: what the eye would see there, and more as the view narrows.
         * Town light, moonlight and twilight each take stars away.
         */
        fun limit(p: SkyPicture): Float {
            val moonUp = ((p.moment.moon.z + 0.03) / 0.28).coerceIn(0.0, 1.0)
            val twilight = ((p.moment.sunAltitude + 15.0) / 15.0).coerceIn(0.0, 1.4)
            return (6.3 - 3.2 * p.glow + 1.1 * log2(70.0 / p.camera.fov) - 1.3 * p.moment.moonState.illuminated * moonUp - 7.5 * twilight * twilight).toFloat()
        }

        /** The Moon is half a degree wide, a dot in a wide view, so it is drawn larger until the view is narrow. */
        fun moonRadius(p: SkyPicture): Double = max(SolarSystem.moonRadiusDeg(p.moment.moonState.distanceKm) * DEG, p.camera.halfHeight * 0.030)

        internal fun starVertices(c: SkyCatalog): FloatArray {
            val out = FloatArray(c.size * 7)
            for (i in 0 until c.size) {
                c.directions.copyInto(out, i * 7, i * 3, i * 3 + 3)
                SkyCatalog.starColour(c.colours[i]).copyInto(out, i * 7 + 3)
                out[i * 7 + 6] = (c.magnitudes[i] + 2f) / 10f
            }
            return out
        }

        /** Two triangles per step, six steps per line, so long lines bend with the sky. */
        internal fun lineVertices(c: SkyCatalog): FloatArray {
            val steps = 6
            val out = FloatArray(c.constellations.sumOf { it.segments.size / 2 } * steps * 6 * LINE_FLOATS)
            var o = 0
            for (con in c.constellations) {
                val count = con.segments.size / 2
                for (s in 0 until count) for (k in 0 until steps) {
                    val a = k / steps.toFloat(); val b = (k + 1) / steps.toFloat()
                    for ((along, side) in listOf(a to -1f, b to -1f, a to 1f, a to 1f, b to -1f, b to 1f)) {
                        val from = con.segments[s * 2]; val to = con.segments[s * 2 + 1]
                        c.directions.copyInto(out, o, from * 3, from * 3 + 3); c.directions.copyInto(out, o + 3, to * 3, to * 3 + 3)
                        out[o + 6] = along; out[o + 7] = side; out[o + 8] = con.index.toFloat(); out[o + 9] = (s + along) / count
                        o += LINE_FLOATS
                    }
                }
            }
            return out
        }
    }
}
