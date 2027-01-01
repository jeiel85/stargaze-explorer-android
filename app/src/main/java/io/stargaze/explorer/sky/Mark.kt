package io.stargaze.explorer.sky

import io.stargaze.explorer.astro.Planet
import io.stargaze.explorer.astro.Vec3

/** Anything in the sky that can be pointed at. */
sealed interface Mark {
    data class Star(val index: Int) : Mark
    data class Figure(val index: Int) : Mark
    data class Wanderer(val planet: Planet) : Mark
    data class Deep(val index: Int) : Mark
    data object Moon : Mark
    data object Sun : Mark
}

/** East-north-up direction of a mark at [moment]. */
fun Mark.direction(moment: SkyMoment, catalog: SkyCatalog): Vec3 = when (this) {
    is Mark.Star -> moment.horizontal(catalog.direction(index))
    is Mark.Figure -> moment.horizontal(catalog.constellations[index].direction)
    is Mark.Wanderer -> moment.planets.getValue(planet).first
    is Mark.Deep -> moment.horizontal(catalog.deepSky[index].direction)
    Mark.Moon -> moment.moon
    Mark.Sun -> moment.sun
}

fun Mark.title(catalog: SkyCatalog): String = when (this) {
    is Mark.Star -> catalog.nameOf[index]?.label ?: "이름 없는 별"
    is Mark.Figure -> catalog.constellations[index].korean
    is Mark.Wanderer -> planet.korean
    is Mark.Deep -> catalog.deepSky[index].korean
    Mark.Moon -> "달"
    Mark.Sun -> "해"
}
