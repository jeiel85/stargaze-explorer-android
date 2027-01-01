package io.stargaze.explorer.sky

import android.content.Context
import io.stargaze.explorer.astro.Equatorial
import io.stargaze.explorer.astro.Vec3
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** One of the 88 constellations. Star numbers index into [SkyCatalog]. */
class Constellation(
    val index: Int,
    val id: String,
    val korean: String,
    val latin: String,
    val about: String,
    /** Middle of the figure, J2000. */
    val centre: Equatorial,
    /** Angle from the middle to the farthest star of the figure, degrees. */
    val radius: Double,
    /** Pairs of star numbers, one pair per line. */
    val segments: IntArray,
) {
    val direction: Vec3 = centre.toVec()
    val stars: IntArray = segments.distinct().toIntArray()

    /** True when the middle of the figure climbs at least ten degrees at [latitude]. */
    fun rises(latitude: Double) = 90.0 - abs(latitude - centre.dec) > 10.0

    /** True when the whole figure stays above the horizon all night at [latitude]. */
    fun neverSets(latitude: Double) = centre.dec - radius > 90.0 - latitude
}

/** A star people call by name. */
class StarName(val star: Int, val constellation: String, val bayer: String, val korean: String, val note: String) {
    val label get() = korean.ifEmpty { bayer }
}

enum class DeepSkyKind(val korean: String) { GALAXY("은하"), NEBULA("성운"), OPEN("산개성단"), GLOBULAR("구상성단") }

class DeepSky(val id: String, val korean: String, val kind: DeepSkyKind, val position: Equatorial, val magnitude: Double, val about: String) {
    val direction: Vec3 = position.toVec()
}

/**
 * Every star brighter than magnitude 6.5, the 88 figures and a few famous deep-sky objects.
 * Built by tools/sky/build.py from Wikidata (CC0); see NOTICE.md.
 */
class SkyCatalog(
    /** J2000 unit vectors, xyz per star, with proper motion carried to 2027. Brightest first. */
    val directions: FloatArray,
    val magnitudes: FloatArray,
    /** B-V colour index, NaN when unknown. */
    val colours: FloatArray,
    val constellations: List<Constellation>,
    val names: List<StarName>,
    val deepSky: List<DeepSky>,
) {
    val size get() = magnitudes.size
    private val byId = constellations.associateBy { it.id }
    private val byName = constellations.associateBy { it.korean }
    val nameOf: Map<Int, StarName> = names.associateBy { it.star }

    fun direction(star: Int) = Vec3(directions[star * 3].toDouble(), directions[star * 3 + 1].toDouble(), directions[star * 3 + 2].toDouble())

    operator fun get(id: String): Constellation? = byId[id]

    /** Finds a constellation by the Korean name stored in a journal entry, including spellings used before 2.0. */
    fun named(korean: String): Constellation? = byName[korean] ?: byId[OLD_NAMES[korean]]

    /** The figure nearest to a J2000 direction, measured to its nearest line, or null when none is within [within] degrees. */
    fun nearest(j2000: Vec3, within: Double): Constellation? {
        var best: Constellation? = null; var bestAngle = within
        for (c in constellations) {
            if (c.direction.angleTo(j2000) > c.radius + bestAngle) continue
            for (i in c.segments.indices step 2) {
                val a = distanceToArc(j2000, direction(c.segments[i]), direction(c.segments[i + 1]))
                if (a < bestAngle) { bestAngle = a; best = c }
            }
            // Inside a large figure such as the square of Pegasus no line may be near.
            val inside = c.direction.angleTo(j2000) * 0.8
            if (inside < bestAngle && inside < c.radius * 0.5) { bestAngle = inside; best = c }
        }
        return best
    }

    private fun distanceToArc(p: Vec3, a: Vec3, b: Vec3): Double {
        val n = a.cross(b)
        if (n.length < 1e-9) return p.angleTo(a)
        val q = (p - n.unit() * p.dot(n.unit()))
        val onArc = a.cross(q).dot(n) >= 0 && q.cross(b).dot(n) >= 0
        return if (onArc) abs(90.0 - p.angleTo(n)) else minOf(p.angleTo(a), p.angleTo(b))
    }

    companion object {
        private val OLD_NAMES = mapOf("카시오페아자리" to "Cas", "카시오페이아 자리" to "Cas")

        @Volatile private var loaded: SkyCatalog? = null

        fun get(context: Context): SkyCatalog = loaded ?: synchronized(this) {
            loaded ?: context.assets.let { a -> parse(a.open("sky/stars.bin"), a.open("sky/figures.txt")) }.also { loaded = it }
        }

        fun parse(stars: InputStream, figures: InputStream): SkyCatalog {
            val buf = ByteBuffer.wrap(stars.use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
            val n = buf.int
            val dir = FloatArray(n * 3); val mag = FloatArray(n); val bv = FloatArray(n)
            for (i in 0 until n) {
                dir[i * 3] = buf.float; dir[i * 3 + 1] = buf.float; dir[i * 3 + 2] = buf.float
                mag[i] = buf.short / 100f
                bv[i] = buf.short.let { if (it == Short.MIN_VALUE) Float.NaN else it / 1000f }
            }
            val cons = ArrayList<Constellation>(88); val names = ArrayList<StarName>(); val deep = ArrayList<DeepSky>()
            figures.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val f = line.split('|')
                    when (f[0]) {
                        "C" -> cons += Constellation(
                            cons.size, f[1], f[2], f[3], f[4], Equatorial(f[5].toDouble(), f[6].toDouble()), f[7].toDouble(),
                            f[8].split(' ').map { it.toInt() }.toIntArray(),
                        )
                        "N" -> names += StarName(f[1].toInt(), f[2], f[3], f[4], f[5])
                        "D" -> deep += DeepSky(f[1], f[2], DeepSkyKind.valueOf(f[3]), Equatorial(f[4].toDouble(), f[5].toDouble()), f[6].toDouble(), f[7])
                    }
                }
            }
            return SkyCatalog(dir, mag, bv, cons, names, deep)
        }

        // Colour index to the colour a dark-adapted camera sees. preview.py uses the same table.
        private val COLOUR_AT = floatArrayOf(-.35f, 0f, .3f, .6f, 1f, 1.5f, 2.2f)
        private val COLOUR = arrayOf(
            floatArrayOf(.62f, .74f, 1f), floatArrayOf(.78f, .86f, 1f), floatArrayOf(.95f, .96f, 1f), floatArrayOf(1f, .95f, .86f),
            floatArrayOf(1f, .84f, .64f), floatArrayOf(1f, .70f, .44f), floatArrayOf(1f, .56f, .30f),
        )

        fun starColour(bv: Float): FloatArray {
            if (bv.isNaN()) return floatArrayOf(1f, .98f, .95f)
            val v = bv.coerceIn(COLOUR_AT.first(), COLOUR_AT.last())
            val i = (1 until COLOUR_AT.size).first { v <= COLOUR_AT[it] }
            val u = (v - COLOUR_AT[i - 1]) / (COLOUR_AT[i] - COLOUR_AT[i - 1])
            return FloatArray(3) { COLOUR[i - 1][it] + (COLOUR[i][it] - COLOUR[i - 1][it]) * u }
        }
    }
}
