package io.stargaze.explorer.ui

import io.stargaze.explorer.astro.MoonState
import io.stargaze.explorer.astro.Night
import io.stargaze.explorer.astro.Planet
import io.stargaze.explorer.astro.Showing
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.astro.SkyTime
import io.stargaze.explorer.astro.SolarSystem
import io.stargaze.explorer.astro.showing
import io.stargaze.explorer.astro.showingJ2000
import io.stargaze.explorer.data.astro.MeteorShowerPeak
import io.stargaze.explorer.sky.Constellation
import io.stargaze.explorer.sky.SkyCatalog

/** What tonight offers at one place, worked out from positions alone. */
class Tonight(
    val night: Night,
    val moon: MoonState,
    /** When the Moon stands in the starry part of the night. */
    val moonUp: List<LongRange>,
    val planets: List<PlanetShowing>,
    val figures: List<Pair<Constellation, Showing>>,
    val showers: List<ShowerNight>,
) {
    class PlanetShowing(val planet: Planet, val showing: Showing, val magnitude: Double)
    class ShowerNight(val peak: MeteorShowerPeak, val moon: MoonState)

    companion object {
        /** Figures a beginner can find, the easiest first. */
        private val WELL_KNOWN = listOf("Ori", "UMa", "Cas", "Sco", "Cyg", "Lyr", "Aql", "Leo", "Tau", "Gem", "Sgr", "Peg", "Boo", "And", "CMa", "Vir", "Per", "Aur", "UMi", "CrB", "Crv", "Her", "Del", "Cep", "PsA", "Ari", "Lib", "Cet", "Oph", "Lep")

        fun plan(now: Long, site: Site, catalog: SkyCatalog, showers: List<MeteorShowerPeak>): Tonight {
            val night = Night.coming(now, site)
            val hours = night.starry
            val middle = (hours.first + hours.last) / 2
            val planets = Planet.entries.mapNotNull { p ->
                night.showing(p)?.let { PlanetShowing(p, it, SolarSystem.planet(p, SkyTime.julianDay(it.best)).magnitude) }
            }.sortedBy { it.magnitude }
            // Two hours into the night is when most people look up.
            val evening = (hours.first + 2 * 3_600_000L).coerceAtMost(hours.last)
            val figures = WELL_KNOWN.mapNotNull { catalog[it] }.mapNotNull { c -> night.showingJ2000(c.direction, 25.0)?.let { c to it } }
                .filter { (_, s) -> evening in s.from..s.to }.take(8)
            val up = ArrayList<LongRange>()
            var from: Long? = if (Night.moonAltitude(hours.first, site) > 0) hours.first else null
            for (c in night.moonCrossings) if (c.millis in hours) {
                if (c.rising) from = c.millis else { from?.let { up += it..c.millis }; from = null }
            }
            from?.let { if (it < hours.last) up += it..hours.last }
            return Tonight(
                night, SolarSystem.moon(SkyTime.julianDay(middle)), up, planets, figures,
                showers.map { ShowerNight(it, SolarSystem.moon(SkyTime.julianDay(it.peakMillis))) },
            )
        }
    }
}
