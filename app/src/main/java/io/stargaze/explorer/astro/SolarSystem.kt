package io.stargaze.explorer.astro

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin

enum class Planet(val korean: String, val color: Int) {
    MERCURY("수성", 0xFFD9CFC2.toInt()),
    VENUS("금성", 0xFFFFF6DE.toInt()),
    MARS("화성", 0xFFFF9A63.toInt()),
    JUPITER("목성", 0xFFFFEBCB.toInt()),
    SATURN("토성", 0xFFF3DCA6.toInt()),
}

/** Where a body is, in the equator and equinox of date. */
data class BodyPosition(val direction: Vec3, val distanceAu: Double, val magnitude: Double) {
    val equatorial get() = Equatorial.of(direction)
}

/** The Moon: geocentric position, how much is lit, and its place in the month. */
data class MoonState(
    val direction: Vec3,
    val distanceKm: Double,
    /** 0 new, 1 full. */
    val illuminated: Double,
    /** Moon minus Sun ecliptic longitude, 0 new, 90 first quarter, 180 full. */
    val elongation: Double,
) {
    val equatorial get() = Equatorial.of(direction)
    val korean: String
        get() = when {
            elongation < 12 || elongation >= 348 -> "삭"
            elongation < 78 -> "초승달"
            elongation < 102 -> "상현달"
            elongation < 168 -> "차오르는 달"
            elongation < 192 -> "보름달"
            elongation < 258 -> "기우는 달"
            elongation < 282 -> "하현달"
            else -> "그믐달"
        }
}

object SolarSystem {

    /** Apparent geocentric ecliptic longitude and distance of the Sun (Meeus ch. 25, 0.01 degrees). */
    private fun sunEcliptic(jdUt: Double): Pair<Double, Double> {
        val t = SkyTime.centuries(jdUt + SkyTime.DELTA_T_DAYS)
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val m = (357.52911 + 35999.05029 * t - 0.0001537 * t * t) * DEG
        val e = 0.016708634 - 0.000042037 * t - 0.0000001267 * t * t
        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(m) +
            (0.019993 - 0.000101 * t) * sin(2 * m) + 0.000289 * sin(3 * m)
        val r = 1.000001018 * (1 - e * e) / (1 + e * cos(m + c * DEG))
        val omega = (125.04 - 1934.136 * t) * DEG
        return norm360(l0 + c - 0.00569 - 0.00478 * sin(omega)) to r
    }

    fun sunLongitude(jdUt: Double): Double = sunEcliptic(jdUt).first

    fun sun(jdUt: Double): BodyPosition {
        val (lon, r) = sunEcliptic(jdUt)
        return BodyPosition(eclipticToEquatorial(lon, 0.0, jdUt), r, -26.74)
    }

    private fun eclipticToEquatorial(lon: Double, lat: Double, jdUt: Double): Vec3 {
        val eps = SkyTime.obliquity(SkyTime.centuries(jdUt)) * DEG
        val v = Vec3.ofAngles(lon, lat)
        return Vec3(v.x, v.y * cos(eps) - v.z * sin(eps), v.y * sin(eps) + v.z * cos(eps))
    }

    // Periodic terms of the Moon (Meeus tables 47.A and 47.B), largest first: D, M, M', F, then
    // sin coefficient of longitude (1e-6 deg) and cos coefficient of distance (1e-3 km).
    private val MOON_LR = intArrayOf(
        0, 0, 1, 0, 6288774, -20905355, 2, 0, -1, 0, 1274027, -3699111, 2, 0, 0, 0, 658314, -2955968,
        0, 0, 2, 0, 213618, -569925, 0, 1, 0, 0, -185116, 48888, 0, 0, 0, 2, -114332, -3149,
        2, 0, -2, 0, 58793, 246158, 2, -1, -1, 0, 57066, -152138, 2, 0, 1, 0, 53322, -170733,
        2, -1, 0, 0, 45758, -204586, 0, 1, -1, 0, -40923, -129620, 1, 0, 0, 0, -34720, 108743,
        0, 1, 1, 0, -30383, 104755, 2, 0, 0, -2, 15327, 10321, 0, 0, 1, 2, -12528, 0,
        0, 0, 1, -2, 10980, 79661, 4, 0, -1, 0, 10675, -34782, 0, 0, 3, 0, 10034, -23210,
        4, 0, -2, 0, 8548, -21636, 2, 1, -1, 0, -7888, 24208, 2, 1, 0, 0, -6766, 30824,
        1, 0, -1, 0, -5163, -8379, 1, 1, 0, 0, 4987, -16675, 2, -1, 1, 0, 4036, -12831,
        2, 0, 2, 0, 3994, -10445, 4, 0, 0, 0, 3861, -11650, 2, 0, -3, 0, 3665, 14403,
        0, 1, -2, 0, -2689, -7003, 2, 0, -1, 2, -2602, 0, 2, -1, -2, 0, 2390, 10056,
        1, 0, 1, 0, -2348, 6322, 2, -2, 0, 0, 2236, -9884, 0, 1, 2, 0, -2120, 5751,
        0, 2, 0, 0, -2069, 0, 2, -2, -1, 0, 2048, -4950, 2, 0, 1, -2, -1773, 4130,
        2, 0, 0, 2, -1595, 0, 4, -1, -1, 0, 1215, -3958, 0, 0, 2, 2, -1110, 0,
    )
    private val MOON_B = intArrayOf(
        0, 0, 0, 1, 5128122, 0, 0, 1, 1, 280602, 0, 0, 1, -1, 277693, 2, 0, 0, -1, 173237,
        2, 0, -1, 1, 55413, 2, 0, -1, -1, 46271, 2, 0, 0, 1, 32573, 0, 0, 2, 1, 17198,
        2, 0, 1, -1, 9266, 0, 0, 2, -1, 8822, 2, -1, 0, -1, 8216, 2, 0, -2, -1, 4324,
        2, 0, 1, 1, 4200, 2, 1, 0, -1, -3359, 2, -1, -1, 1, 2463, 2, -1, 0, 1, 2211,
        2, -1, -1, -1, 2065, 0, 1, -1, -1, -1870, 4, 0, -1, -1, 1828, 0, 1, 0, 1, -1794,
        0, 0, 0, 3, -1749, 0, 1, -1, 1, -1565, 1, 0, 0, 1, -1491, 0, 1, 1, 1, -1475,
        0, 1, 1, -1, -1410, 0, 1, 0, -1, -1344, 1, 0, 0, -1, -1335, 0, 0, 3, 1, 1107,
    )

    /** Ecliptic longitude, latitude (degrees) and distance (km). Good to about 0.01 degrees. */
    fun moonEcliptic(jdUt: Double): Triple<Double, Double, Double> {
        val t = SkyTime.centuries(jdUt + SkyTime.DELTA_T_DAYS)
        val t2 = t * t; val t3 = t2 * t
        val lp = 218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t3 / 538841
        val d = (297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t3 / 545868) * DEG
        val m = (357.5291092 + 35999.0502909 * t - 0.0001536 * t2) * DEG
        val mp = (134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t3 / 69699) * DEG
        val f = (93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t3 / 3526000) * DEG
        val e = 1 - 0.002516 * t - 0.0000074 * t2
        fun ecc(k: Int) = when (abs(k)) { 1 -> e; 2 -> e * e; else -> 1.0 }

        var sl = 0.0; var sr = 0.0; var sb = 0.0
        for (i in MOON_LR.indices step 6) {
            val a = MOON_LR[i] * d + MOON_LR[i + 1] * m + MOON_LR[i + 2] * mp + MOON_LR[i + 3] * f
            val k = ecc(MOON_LR[i + 1])
            sl += k * MOON_LR[i + 4] * sin(a); sr += k * MOON_LR[i + 5] * cos(a)
        }
        for (i in MOON_B.indices step 5) {
            val a = MOON_B[i] * d + MOON_B[i + 1] * m + MOON_B[i + 2] * mp + MOON_B[i + 3] * f
            sb += ecc(MOON_B[i + 1]) * MOON_B[i + 4] * sin(a)
        }
        val a1 = (119.75 + 131.849 * t) * DEG
        val a2 = (53.09 + 479264.290 * t) * DEG
        val a3 = (313.45 + 481266.484 * t) * DEG
        val l = lp * DEG
        sl += 3958 * sin(a1) + 1962 * sin(l - f) + 318 * sin(a2)
        sb += -2235 * sin(l) + 382 * sin(a3) + 175 * sin(a1 - f) + 175 * sin(a1 + f) + 127 * sin(l - mp) - 115 * sin(l + mp)
        return Triple(norm360(lp + sl / 1e6), sb / 1e6, 385000.56 + sr / 1000)
    }

    fun moon(jdUt: Double): MoonState {
        val (lon, lat, dist) = moonEcliptic(jdUt)
        val (sunLon, sunR) = sunEcliptic(jdUt)
        // Meeus 48.2, 48.3, 48.1
        val psi = acos((cos(lat * DEG) * cos((lon - sunLon) * DEG)).coerceIn(-1.0, 1.0))
        val rKm = sunR * AU_KM
        val phase = atan2(rKm * sin(psi), dist - rKm * cos(psi))
        return MoonState(eclipticToEquatorial(lon, lat, jdUt), dist, (1 + cos(phase)) / 2, norm360(lon - sunLon))
    }

    /**
     * The Moon is near enough that an observer sees it up to a degree lower than geocentric.
     * Returns the corrected direction in the same of-date equatorial frame.
     */
    fun moonFrom(site: Site, jdUt: Double, moon: MoonState = moon(jdUt)): Vec3 {
        val zenith = Vec3.ofAngles(SkyTime.gmst(jdUt) + site.longitude, site.latitude)
        return (moon.direction * moon.distanceKm - zenith * EARTH_RADIUS_KM).unit()
    }

    // JPL approximate elements, 1800-2050, J2000 ecliptic (Standish): a, e, I, L, long.peri, long.node, each with its rate per century.
    private val EARTH = doubleArrayOf(1.00000261, 0.00000562, 0.01671123, -0.00004392, -0.00001531, -0.01294668, 100.46457166, 35999.37244981, 102.93768193, 0.32327364, 0.0, 0.0)
    private val ELEMENTS = mapOf(
        Planet.MERCURY to doubleArrayOf(0.38709927, 0.00000037, 0.20563593, 0.00001906, 7.00497902, -0.00594749, 252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081),
        Planet.VENUS to doubleArrayOf(0.72333566, 0.00000390, 0.00677672, -0.00004107, 3.39467605, -0.00078890, 181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418),
        Planet.MARS to doubleArrayOf(1.52371034, 0.00001847, 0.09339410, 0.00007882, 1.84969142, -0.00813131, -4.55343205, 19140.30268499, -23.94362959, 0.44441088, 49.55953891, -0.29257343),
        Planet.JUPITER to doubleArrayOf(5.20288700, -0.00011607, 0.04838624, -0.00013253, 1.30439695, -0.00183714, 34.39644051, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106),
        Planet.SATURN to doubleArrayOf(9.53667594, -0.00125060, 0.05386179, -0.00050991, 2.48599187, 0.00193609, 49.95424423, 1222.49362201, 92.59887831, -0.41897216, 113.66242448, -0.28867794),
    )

    private fun heliocentric(el: DoubleArray, t: Double): Vec3 {
        fun at(i: Int) = el[2 * i] + el[2 * i + 1] * t
        val a = at(0); val e = at(1); val inc = at(2) * DEG; val node = at(5) * DEG
        val peri = (at(4) - at(5)) * DEG
        val m = angleDiff(at(3) - at(4), 0.0) * DEG
        var ea = m + e * sin(m)
        repeat(8) { ea -= (ea - e * sin(ea) - m) / (1 - e * cos(ea)) }
        val x = a * (cos(ea) - e)
        val y = a * kotlin.math.sqrt(1 - e * e) * sin(ea)
        val cw = cos(peri); val sw = sin(peri); val co = cos(node); val so = sin(node); val ci = cos(inc); val si = sin(inc)
        return Vec3(
            (cw * co - sw * so * ci) * x + (-sw * co - cw * so * ci) * y,
            (cw * so + sw * co * ci) * x + (-sw * so + cw * co * ci) * y,
            sw * si * x + cw * si * y,
        )
    }

    /** Geocentric position of date, with light time. Good to a few arcminutes (Saturn up to about 10). */
    fun planet(planet: Planet, jdUt: Double): BodyPosition {
        val tt = jdUt + SkyTime.DELTA_T_DAYS
        val el = ELEMENTS.getValue(planet)
        val earth = heliocentric(EARTH, SkyTime.centuries(tt))
        var p = heliocentric(el, SkyTime.centuries(tt))
        var g = p - earth
        repeat(2) { p = heliocentric(el, SkyTime.centuries(tt - g.length * LIGHT_DAYS_PER_AU)); g = p - earth }
        val eps = 23.43928 * DEG
        val eq = Vec3(g.x, g.y * cos(eps) - g.z * sin(eps), g.y * sin(eps) + g.z * cos(eps))
        return BodyPosition((SkyFrame.precession(jdUt) * eq).unit(), g.length, magnitude(planet, p, g, earth, jdUt))
    }

    /** Visual magnitude from distance and phase angle (Meeus ch. 41). */
    private fun magnitude(planet: Planet, helio: Vec3, geo: Vec3, earth: Vec3, jd: Double): Double {
        val r = helio.length; val d = geo.length; val re = earth.length
        val i = acos(((r * r + d * d - re * re) / (2 * r * d)).coerceIn(-1.0, 1.0)) / DEG
        val base = 5 * log10(r * d)
        return when (planet) {
            Planet.MERCURY -> -0.42 + base + 0.0380 * i - 0.000273 * i * i + 0.000002 * i * i * i
            Planet.VENUS -> -4.40 + base + 0.0009 * i + 0.000239 * i * i - 0.00000065 * i * i * i
            Planet.MARS -> -1.52 + base + 0.016 * i
            Planet.JUPITER -> -9.40 + base + 0.005 * i
            Planet.SATURN -> {
                // The rings add up to a magnitude; their tilt toward Earth decides how much (Meeus 45.1).
                val t = SkyTime.centuries(jd)
                val lam = atan2(geo.y, geo.x); val bet = atan2(geo.z, hypot(geo.x, geo.y))
                val inc = (28.075216 - 0.012998 * t) * DEG; val node = 169.508470 * DEG
                val s = abs(sin(inc) * cos(bet) * sin(lam - node) - cos(inc) * sin(bet))
                -8.88 + base + 0.044 * i - 2.60 * s + 1.25 * s * s
            }
        }
    }

    /** Apparent radius of the Moon in degrees. */
    fun moonRadiusDeg(distanceKm: Double): Double = asin(1737.4 / distanceKm) / DEG

    const val AU_KM = 149_597_870.7
    private const val EARTH_RADIUS_KM = 6378.14
    private const val LIGHT_DAYS_PER_AU = 0.0057755183
}
