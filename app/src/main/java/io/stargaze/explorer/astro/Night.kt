package io.stargaze.explorer.astro

import kotlin.math.floor

/** A moment something crosses an altitude. */
data class Crossing(val millis: Long, val rising: Boolean)

/**
 * One night at one place, from sunset to sunrise. Moments are null where the Sun never gets there,
 * as in a polar summer or in June twilight far north.
 */
class Night(
    val site: Site,
    /** Local noon before and after the night; everything else lies between them. */
    val noon: Long,
    val nextNoon: Long,
    val sunset: Long?,
    /** When bright stars come out: the Sun 8 degrees down. */
    val starsOut: Long?,
    /** Full darkness: the Sun 18 degrees down. */
    val dark: Long?,
    val dawn: Long?,
    val starsGone: Long?,
    val sunrise: Long?,
    val moonCrossings: List<Crossing>,
) {
    /** The part of the night with stars, or a stand-in around midnight where twilight never ends. */
    val starry: LongRange get() {
        if (alwaysDark) return noon..nextNoon
        val middle = (noon + nextNoon) / 2
        return (starsOut ?: middle)..(starsGone ?: middle)
    }

    /** Polar night: even at noon the Sun is too low to hide the stars. */
    val alwaysDark: Boolean by lazy { starsOut == null && sunAltitude(noon, site) < STARS_OUT }

    companion object {
        const val SUN_RISE_SET = -0.833
        const val STARS_OUT = -8.0
        const val DARK = -18.0
        private const val DAY = 86_400_000L
        private const val STEP = 600_000L

        fun sunAltitude(millis: Long, site: Site): Double {
            val jd = SkyTime.julianDay(millis)
            return Horizontal.of(SkyFrame.equatorialToHorizontal(jd, site) * SolarSystem.sun(jd).direction).altitude
        }

        fun moonAltitude(millis: Long, site: Site): Double {
            val jd = SkyTime.julianDay(millis)
            return Horizontal.of(SkyFrame.equatorialToHorizontal(jd, site) * SolarSystem.moonFrom(site, jd)).altitude
        }

        /** The night going on at [millis], or the coming one when it is day. */
        fun around(millis: Long, site: Site): Night {
            val noon = noonBefore(millis, site)
            val night = between(noon, site)
            val over = night.sunrise?.let { millis > it } ?: false
            return if (over) between(noon + DAY, site) else night
        }

        /** The night whose stars are out at [millis] or still to come. From the morning twilight on that is the next one. */
        fun coming(millis: Long, site: Site): Night = around(millis, site).let { n -> if (n.starsGone != null && millis > n.starsGone) between(n.nextNoon, site) else n }

        private fun noonBefore(millis: Long, site: Site): Long {
            val shift = (site.longitude / 15.0 * 3_600_000).toLong()
            val half = DAY / 2
            return floor((millis + shift - half).toDouble() / DAY).toLong() * DAY + half - shift
        }

        private fun between(noon: Long, site: Site): Night {
            val end = noon + DAY
            val sun = sample(noon, end) { sunAltitude(it, site) }
            fun down(level: Double) = crossings(sun, level) { sunAltitude(it, site) }.firstOrNull { !it.rising }?.millis
            fun up(level: Double) = crossings(sun, level) { sunAltitude(it, site) }.lastOrNull { it.rising }?.millis
            val moon = sample(noon, end) { moonAltitude(it, site) }
            return Night(
                site, noon, end, down(SUN_RISE_SET), down(STARS_OUT), down(DARK), up(DARK), up(STARS_OUT), up(SUN_RISE_SET),
                crossings(moon, SUN_RISE_SET) { moonAltitude(it, site) },
            )
        }

        private fun sample(from: Long, to: Long, f: (Long) -> Double): List<Pair<Long, Double>> =
            (from..to step STEP).map { it to f(it) }

        private fun crossings(samples: List<Pair<Long, Double>>, level: Double, f: (Long) -> Double): List<Crossing> =
            samples.zipWithNext().mapNotNull { (a, b) ->
                if ((a.second < level) == (b.second < level)) return@mapNotNull null
                val rising = b.second > a.second
                var lo = a.first; var hi = b.first
                while (hi - lo > 5_000) { val mid = (lo + hi) / 2; if ((f(mid) < level) == rising) lo = mid else hi = mid }
                Crossing((lo + hi) / 2, rising)
            }
    }
}

/** When and where something is best placed during a night. */
data class Showing(val from: Long, val to: Long, val best: Long, val at: Horizontal)

/**
 * Follows a direction through the starry hours and keeps the time it stands above [minAltitude].
 * Returns null when it never does.
 */
fun Night.showing(minAltitude: Double, equatorialOfDate: (jd: Double) -> Vec3): Showing? {
    val hours = starry
    if (hours.first >= hours.last) return null
    val step = 600_000L
    val seen = (hours.first..hours.last step step).map { t ->
        val jd = SkyTime.julianDay(t)
        t to Horizontal.of(SkyFrame.equatorialToHorizontal(jd, site) * equatorialOfDate(jd))
    }.filter { it.second.altitude >= minAltitude }
    if (seen.isEmpty()) return null
    val best = seen.maxBy { it.second.altitude }
    return Showing(seen.first().first, seen.last().first, best.first, best.second)
}

fun Night.showing(planet: Planet, minAltitude: Double = 8.0): Showing? = showing(minAltitude) { SolarSystem.planet(planet, it).direction }

fun Night.showingJ2000(direction: Vec3, minAltitude: Double = 20.0): Showing? {
    val ofDate = SkyFrame.precession(SkyTime.julianDay(noon)) * direction
    return showing(minAltitude) { ofDate }
}

/** Plain words for a place in the sky. */
object SkyWords {
    private val POINTS = listOf("북쪽", "북동쪽", "동쪽", "남동쪽", "남쪽", "남서쪽", "서쪽", "북서쪽")

    fun direction(azimuth: Double): String = POINTS[floor(norm360(azimuth + 22.5) / 45.0).toInt() % 8]

    fun height(altitude: Double): String = when {
        altitude < 0 -> "땅 아래"
        altitude < 20 -> "낮게"
        altitude < 50 -> "중간 높이"
        altitude < 75 -> "높이"
        else -> "머리 위"
    }

    /** "남쪽 하늘 중간 높이"; overhead a compass point means nothing, so it is left out. */
    fun place(h: Horizontal): String = when {
        h.altitude >= 75 -> "머리 위"
        h.altitude < 0 -> "${direction(h.azimuth)} 땅 아래"
        else -> "${direction(h.azimuth)} 하늘 ${height(h.altitude)}"
    }

}
