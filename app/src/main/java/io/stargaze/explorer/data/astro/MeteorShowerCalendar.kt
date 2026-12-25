package io.stargaze.explorer.data.astro

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.sin

/**
 * A major annual meteor shower. The peak is defined by the Sun's ecliptic longitude
 * (equinox J2000.0), so the calendar date can be computed for any year instead of being
 * typed in per year.
 *
 * Source of [solarLongitude] and [zhr]: International Meteor Organization,
 * "Meteor Shower Calendar" 2026 and 2027 editions, Table 5 (Working List of Visual Meteor Showers).
 */
data class MeteorShower(
    val code: String,
    val name: String,
    val solarLongitude: Double,
    val zhr: Int,
    val parentBody: String,
    /** Rough calendar position of the peak, used only as the starting point of the solver. */
    val approxMonth: Int,
    val approxDay: Int,
)

data class MeteorShowerPeak(
    val shower: MeteorShower,
    val year: Int,
    val peakMillis: Long,
) {
    /** Stable id for subscriptions, e.g. "PER-2027". */
    val key: String get() = "${shower.code}-$year"
}

object MeteorShowerCalendar {

    val SHOWERS = listOf(
        MeteorShower("QUA", "사분의자리 유성우", 283.15, 80, "소행성 2003 EH1", 1, 3),
        MeteorShower("LYR", "4월 거문고자리 유성우", 32.32, 18, "혜성 C/1861 G1 (대처)", 4, 22),
        MeteorShower("ETA", "물병자리 에타 유성우", 45.5, 50, "핼리 혜성 (1P/Halley)", 5, 6),
        MeteorShower("PER", "페르세우스자리 유성우", 140.0, 100, "혜성 109P/스위프트-터틀", 8, 13),
        MeteorShower("ORI", "오리온자리 유성우", 208.0, 20, "핼리 혜성 (1P/Halley)", 10, 21),
        MeteorShower("LEO", "사자자리 유성우", 235.27, 15, "혜성 55P/템펠-터틀", 11, 17),
        MeteorShower("GEM", "쌍둥이자리 유성우", 262.2, 150, "소행성 3200 파에톤", 12, 14),
    )

    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val JD_UNIX_EPOCH = 2_440_587.5
    private const val SUN_DEG_PER_DAY = 0.98564736

    /**
     * Geometric ecliptic longitude of the Sun in degrees, referred to the equinox J2000.0.
     * Low-accuracy series from Meeus, "Astronomical Algorithms" ch. 25 (about 0.01 degrees,
     * i.e. roughly a quarter of an hour in the time of a given longitude).
     */
    fun solarLongitudeJ2000(epochMillis: Long): Double {
        val jd = epochMillis / MILLIS_PER_DAY + JD_UNIX_EPOCH
        val t = (jd - 2_451_545.0) / 36_525.0
        val meanLongitude = 280.46646 + 36_000.76983 * t + 0.0003032 * t * t
        val anomaly = Math.toRadians(357.52911 + 35_999.05029 * t - 0.0001537 * t * t)
        val center = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(anomaly) +
            (0.019993 - 0.000101 * t) * sin(2 * anomaly) +
            0.000289 * sin(3 * anomaly)
        // Reduce from the equinox of date to J2000.0 (precession, 1.397 degrees per century).
        val longitude = meanLongitude + center - 1.397 * t
        return ((longitude % 360.0) + 360.0) % 360.0
    }

    /** Moment (epoch millis, UTC) when the Sun reaches the shower's peak longitude in [year]. */
    fun peakMillis(shower: MeteorShower, year: Int): Long {
        val start = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, shower.approxMonth - 1, shower.approxDay, 0, 0, 0)
        }
        var millis = start.timeInMillis.toDouble()
        repeat(8) {
            val current = solarLongitudeJ2000(millis.toLong())
            val diff = ((shower.solarLongitude - current + 540.0) % 360.0) - 180.0
            millis += diff / SUN_DEG_PER_DAY * MILLIS_PER_DAY
        }
        return millis.toLong()
    }

    /**
     * The next peak of every shower, soonest first. A peak up to one day old still counts
     * as "next", so the shower of last night stays listed through the following day.
     */
    fun upcoming(nowMillis: Long): List<MeteorShowerPeak> {
        val from = nowMillis - MILLIS_PER_DAY.toLong()
        val fromYear = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = from
        }.get(Calendar.YEAR)
        return SHOWERS.map { shower ->
            (fromYear..fromYear + 2)
                .map { year -> MeteorShowerPeak(shower, year, peakMillis(shower, year)) }
                .first { it.peakMillis >= from }
        }.sortedBy { it.peakMillis }
    }

    /**
     * When to remind the user: 19:00 local time on the evening that starts the night closest
     * to the peak. A peak before local noon belongs to the night that began the evening before.
     */
    fun reminderMillis(peakMillis: Long, zone: TimeZone): Long {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = peakMillis }
        if (cal.get(Calendar.HOUR_OF_DAY) < 12) cal.add(Calendar.DAY_OF_MONTH, -1)
        cal.set(Calendar.HOUR_OF_DAY, 19)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
