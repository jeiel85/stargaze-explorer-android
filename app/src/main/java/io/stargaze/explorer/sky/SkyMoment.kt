package io.stargaze.explorer.sky

import io.stargaze.explorer.astro.BodyPosition
import io.stargaze.explorer.astro.Horizontal
import io.stargaze.explorer.astro.Mat3
import io.stargaze.explorer.astro.MoonState
import io.stargaze.explorer.astro.Planet
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.astro.SkyFrame
import io.stargaze.explorer.astro.SkyTime
import io.stargaze.explorer.astro.SolarSystem
import io.stargaze.explorer.astro.Vec3

/** The whole sky at one moment and place. Every direction is east-north-up unless named otherwise. */
class SkyMoment(val millis: Long, val site: Site) {
    private val jd = SkyTime.julianDay(millis)

    /** Catalogue directions to the horizon frame. */
    val fromJ2000: Mat3 = SkyFrame.j2000ToHorizontal(jd, site)
    val toGalactic: Mat3 = SkyFrame.J2000_TO_GALACTIC * fromJ2000.transposed()
    private val ofDate = SkyFrame.equatorialToHorizontal(jd, site)

    val sun: Vec3 = ofDate * SolarSystem.sun(jd).direction
    val sunAltitude get() = Horizontal.of(sun).altitude
    val moonState: MoonState = SolarSystem.moon(jd)
    val moon: Vec3 = ofDate * SolarSystem.moonFrom(site, jd, moonState)
    val northPole: Vec3 = ofDate * Vec3(0.0, 0.0, 1.0)

    val planets: Map<Planet, Pair<Vec3, BodyPosition>> by lazy {
        Planet.entries.associateWith { p -> SolarSystem.planet(p, jd).let { (ofDate * it.direction) to it } }
    }

    fun horizontal(j2000: Vec3): Vec3 = fromJ2000 * j2000
}
