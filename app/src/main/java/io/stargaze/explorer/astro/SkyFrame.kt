package io.stargaze.explorer.astro

import kotlin.math.cos
import kotlin.math.sin

/** An observing site in degrees, east and north positive. */
data class Site(val latitude: Double, val longitude: Double)

object SkyTime {
    fun julianDay(epochMillis: Long): Double = epochMillis / 86_400_000.0 + 2_440_587.5
    fun epochMillis(jd: Double): Long = Math.round((jd - 2_440_587.5) * 86_400_000.0)
    fun centuries(jd: Double): Double = (jd - 2_451_545.0) / 36_525.0

    /**
     * Dynamical time minus UT in days. About 69 s in the 2020s and nearly flat, so a constant is
     * enough: 10 s of error moves the Moon by 5 arcseconds.
     */
    const val DELTA_T_DAYS = 69.2 / 86_400.0

    /** Greenwich mean sidereal time in degrees (Meeus 12.4). */
    fun gmst(jdUt: Double): Double {
        val t = centuries(jdUt)
        return norm360(280.46061837 + 360.98564736629 * (jdUt - 2_451_545.0) + t * t * (0.000387933 - t / 38_710_000.0))
    }

    fun obliquity(t: Double): Double = 23.4392911 - 0.0130041667 * t - 1.639e-7 * t * t
}

/** Rotations between the J2000 star catalogue and what an observer sees overhead. */
object SkyFrame {

    /** J2000 equatorial to the mean equator and equinox of date (Meeus 21.2, 21.4). */
    fun precession(jd: Double): Mat3 {
        val t = SkyTime.centuries(jd)
        val zeta = (2306.2181 * t + 0.30188 * t * t + 0.017998 * t * t * t) / 3600 * DEG
        val z = (2306.2181 * t + 1.09468 * t * t + 0.018203 * t * t * t) / 3600 * DEG
        val th = (2004.3109 * t - 0.42665 * t * t - 0.041833 * t * t * t) / 3600 * DEG
        val cz = cos(zeta); val sz = sin(zeta); val cZ = cos(z); val sZ = sin(z); val ct = cos(th); val st = sin(th)
        return Mat3(
            doubleArrayOf(
                cz * ct * cZ - sz * sZ, -sz * ct * cZ - cz * sZ, -st * cZ,
                cz * ct * sZ + sz * cZ, -sz * ct * sZ + cz * cZ, -st * sZ,
                cz * st, -sz * st, ct,
            )
        )
    }

    /** Equatorial of date to east-north-up at [site]. */
    fun equatorialToHorizontal(jdUt: Double, site: Site): Mat3 {
        val lst = (SkyTime.gmst(jdUt) + site.longitude) * DEG
        val c = cos(lst); val s = sin(lst)
        val cp = cos(site.latitude * DEG); val sp = sin(site.latitude * DEG)
        return Mat3(
            doubleArrayOf(
                -s, c, 0.0,
                -sp * c, -sp * s, cp,
                cp * c, cp * s, sp,
            )
        )
    }

    /** J2000 catalogue directions straight to east-north-up. */
    fun j2000ToHorizontal(jdUt: Double, site: Site): Mat3 = equatorialToHorizontal(jdUt, site) * precession(jdUt)

    /** J2000 equatorial to galactic (IAU 1958 system, Hipparcos vol. 1 eq. 1.5.11). */
    val J2000_TO_GALACTIC = Mat3(
        doubleArrayOf(
            -0.0548755604, -0.8734370902, -0.4838350155,
            0.4941094279, -0.4448296300, 0.7469822445,
            -0.8676661490, -0.1980763734, 0.4559837762,
        )
    )
}
