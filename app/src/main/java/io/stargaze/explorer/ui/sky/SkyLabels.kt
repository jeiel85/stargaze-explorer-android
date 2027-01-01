package io.stargaze.explorer.ui.sky

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.stargaze.explorer.astro.Horizontal
import io.stargaze.explorer.astro.Planet
import io.stargaze.explorer.astro.Vec3
import io.stargaze.explorer.sky.Mark
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.sky.SkyController
import io.stargaze.explorer.sky.SkyPicture
import io.stargaze.explorer.sky.SkyRenderer
import io.stargaze.explorer.sky.direction
import io.stargaze.explorer.sky.title
import io.stargaze.explorer.ui.Hahmlet
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.Sans
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val COMPASS = listOf("북", "북동", "동", "남동", "남", "남서", "서", "북서")

/**
 * Names over the sky, placed with the same camera the stars are drawn with.
 * Nothing is written in the highest [ceiling] and lowest [floor] pixels, where the controls and the constellation's page are.
 */
@Composable
fun SkyLabels(controller: SkyController, catalog: SkyCatalog, ceiling: () -> Int, floor: () -> Int, modifier: Modifier = Modifier) {
    val ink = LocalInk.current
    val measurer = rememberTextMeasurer(0)
    val cache = remember { HashMap<Pair<String, TextStyle>, TextLayoutResult>() }
    val figure = remember { TextStyle(fontFamily = Hahmlet, fontSize = 12.sp, letterSpacing = 0.06.sp) }
    val star = remember { TextStyle(fontFamily = Sans, fontSize = 12.sp) }
    val body = remember { TextStyle(fontFamily = Sans, fontSize = 13.sp) }
    val compass = remember { TextStyle(fontFamily = Hahmlet, fontSize = 15.sp) }
    Canvas(modifier.fillMaxSize()) {
        val p = controller.picture ?: return@Canvas
        val taken = ArrayList<Rect>(48)
        fun text(s: String, style: TextStyle) = cache.getOrPut(s to style) { measurer.measure(s, style, softWrap = false) }
        fun spot(v: Vec3): Offset? = p.camera.project(v)?.let { Offset((it.x * 0.5f + 0.5f) * size.width, (0.5f - it.y * 0.5f) * size.height) }
        val top = ceiling(); val bottom = size.height - floor(); val soft = 14.dp.toPx()
        /** Writes a name unless it would sit on another one. It fades out towards the edges instead of being cut by them. */
        fun put(t: TextLayoutResult, corner: Offset, color: Color): Boolean {
            val r = Rect(corner, Size(t.size.width.toFloat(), t.size.height.toFloat()))
            val inside = minOf(r.left, size.width - r.right, minOf(r.top - top, bottom - r.bottom)) / soft
            if (inside <= 0f || taken.any { it.overlaps(r) }) return false
            taken += r; drawText(t, color.copy(alpha = color.alpha * inside.coerceAtMost(1f)), r.topLeft); return true
        }
        fun put(s: String, style: TextStyle, at: Offset, color: Color, below: Float) = text(s, style).let { put(it, Offset(at.x - it.size.width / 2f, at.y + below), color) }
        /** Beside a star, where the figure's own lines do not run through the name. */
        fun putBeside(s: String, at: Offset, lines: List<Offset>, color: Color): Boolean {
            val t = text(s, star)
            return besideStar(at, Size(t.size.width.toFloat(), t.size.height.toFloat()), 8.dp.toPx(), lines).take(3).any { put(t, it, color) }
        }

        val picked = controller.picked
        picked?.let { m -> spot(m.direction(p.moment, catalog))?.let { ring(it, ink.gold) } }

        for (i in COMPASS.indices) {
            val at = spot(Horizontal(i * 45.0, if (i % 2 == 0) -3.4 else -3.0).toVec()) ?: continue
            put(COMPASS[i], if (i % 2 == 0) compass else star, at, if (i == 0) ink.gold else ink.star.copy(alpha = if (i % 2 == 0) 0.85f else 0.5f), 0f)
        }
        val dayLight = p.moment.sunAltitude > -5
        if (p.moment.sun.z > 0.0) spot(p.moment.sun)?.let { put("해", body, it, ink.star, 20.dp.toPx()) }
        if (p.moment.moon.z > 0.0) spot(p.moment.moon)?.let { put("달", body, it, ink.star, SkyRenderer.moonRadius(p).toFloat() / p.camera.halfHeight.toFloat() * size.height / 2 + 5.dp.toPx()) }
        if (!dayLight || p.moment.planets.getValue(Planet.VENUS).first.z > 0) for ((planet, at) in p.moment.planets) {
            if (at.first.z <= 0.01 || (dayLight && planet != Planet.VENUS)) continue
            spot(at.first)?.let { put(planet.korean, body, it, ink.gold, 8.dp.toPx()) }
        }
        if (dayLight) return@Canvas

        val limit = SkyRenderer.limit(p)
        val starLimit = when { p.camera.fov < 24 -> 7f; p.camera.fov < 40 -> 3.6f; p.camera.fov < 80 -> 1.7f; else -> 1.0f }
        val focused = p.focus.takeIf { it >= 0 }?.let { catalog.constellations[it] }
        for (n in catalog.names) {
            val m = catalog.magnitudes[n.star]
            val own = focused != null && n.constellation == focused.id
            if (m > limit || (m > starLimit && !(own && n.korean.isNotEmpty() && p.camera.fov < 80))) continue
            if (n.korean.isEmpty() && p.camera.fov > 24) continue
            val v = p.moment.horizontal(catalog.direction(n.star)); if (v.z < 0.03) continue
            val at = spot(v) ?: continue
            if (!own) { put(n.label, star, at, ink.star.copy(alpha = 0.62f), 7.dp.toPx()); continue }
            val seg = focused!!.segments; val joined = ArrayList<Offset>(4)
            for (i in seg.indices) if (seg[i] == n.star) spot(p.moment.horizontal(catalog.direction(seg[i xor 1])))?.let { joined += it }
            putBeside(n.label, at, joined, ink.star.copy(alpha = 0.9f))
        }
        if (p.camera.fov < 46) for (d in catalog.deepSky) {
            if (d.magnitude > 4.6 + (46 - p.camera.fov) * 0.16) continue
            val v = p.moment.horizontal(d.direction); if (v.z < 0.03) continue
            spot(v)?.let { o -> if (put(d.korean, star, o, ink.quiet, 8.dp.toPx())) drawCircle(ink.quiet, 5.dp.toPx(), o, 0.7f, Stroke(1.dp.toPx())) }
        }
        for (c in catalog.constellations) {
            if (c.index == p.focus) continue
            val v = p.moment.horizontal(c.direction); if (v.z < 0.08) continue
            spot(v)?.let { put(c.korean, figure, it, ink.quiet.copy(alpha = 0.55f), -6.dp.toPx()) }
        }
        controller.wanted?.let { arrow(p, it, catalog, ink.gold, text(it.title(catalog), body)) }
    }
}

/**
 * Top left corners for a name of [size] next to a star at [at], best first: clear of the lines that leave the star
 * for [lines], then turned furthest away from them.
 */
internal fun besideStar(at: Offset, size: Size, gap: Float, lines: List<Offset>): List<Offset> {
    fun crossed(r: Rect) = lines.count { l -> val way = l - at; val n = way.getDistance(); n > 1f && (1..60).any { k -> val d = k * size.height * 0.2f; d < n && r.contains(at + way * (d / n)) } }
    fun towards(d: Offset) = lines.maxOfOrNull { l -> val v = l - at; val n = v.getDistance(); if (n < 1f) -1f else (v.x * d.x + v.y * d.y) / (n * d.getDistance()) } ?: 0f
    return listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f), Offset(1f, 1f), Offset(-1f, 1f), Offset(1f, -1f), Offset(-1f, -1f))
        .map { d -> d to Offset(at.x - size.width / 2 + d.x * (size.width / 2 + gap * if (d.y == 0f) 1f else 0.4f), at.y - size.height / 2 + d.y * (size.height / 2 + gap * if (d.x == 0f) 0.8f else 0.3f)) }
        .sortedWith(compareBy({ (_, corner) -> crossed(Rect(corner, size)) }, { (d, _) -> towards(d) })).map { it.second }
}

private fun DrawScope.ring(at: Offset, color: Color) {
    val r = 15.dp.toPx()
    for (k in 0 until 4) drawArc(color, 20f + 90f * k, 50f, false, Offset(at.x - r, at.y - r), Size(2 * r, 2 * r), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
}

/** Points from the middle of the view to something outside it. */
private fun DrawScope.arrow(p: SkyPicture, mark: Mark, catalog: SkyCatalog, color: Color, name: TextLayoutResult) {
    val v = p.camera.view * mark.direction(p.moment, catalog)
    val flat = hypot(v.x, v.y)
    if (flat < 1e-6) return
    val dx = (v.x / flat).toFloat(); val dy = (-v.y / flat).toFloat()
    val r = size.width * 0.30f; val tip = center + Offset(dx, dy) * r
    val a = atan2(dy, dx); val s = 15.dp.toPx()
    val path = Path().apply {
        moveTo(tip.x - s * cos(a - 0.55f), tip.y - s * sin(a - 0.55f)); lineTo(tip.x, tip.y); lineTo(tip.x - s * cos(a + 0.55f), tip.y - s * sin(a + 0.55f))
    }
    drawPath(path, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
    val back = center + Offset(dx, dy) * (r - 34.dp.toPx())
    drawText(name, color, Offset(back.x - name.size.width / 2f, back.y - name.size.height / 2f))
}

/** What lies under a finger, the nearest and most prominent thing first. */
fun markAt(at: Offset, width: Float, height: Float, reach: Float, p: SkyPicture, catalog: SkyCatalog): Mark? {
    fun gap(v: Vec3): Float {
        if (v.z < 0.0) return Float.MAX_VALUE
        val s = p.camera.project(v) ?: return Float.MAX_VALUE
        return hypot((s.x * 0.5f + 0.5f) * width - at.x, (0.5f - s.y * 0.5f) * height - at.y)
    }
    if (gap(p.moment.moon) < reach) return Mark.Moon
    if (gap(p.moment.sun) < reach) return Mark.Sun
    p.moment.planets.entries.map { it.key to gap(it.value.first) }.minBy { it.second }.let { if (it.second < reach) return Mark.Wanderer(it.first) }
    if (p.moment.sunAltitude > -5) return null
    val limit = SkyRenderer.limit(p)
    var best: Mark? = null; var score = Float.MAX_VALUE
    val eye = p.moment.fromJ2000.transposed() * p.camera.unproject(at.x / width * 2 - 1, 1 - at.y / height * 2)
    for (i in 0 until catalog.size) {
        if (catalog.magnitudes[i] > limit) break          // brightest first
        if (catalog.direction(i).dot(eye) < 0.97) continue
        val g = gap(p.moment.horizontal(catalog.direction(i)))
        // A brighter star wins over a slightly nearer faint one.
        val s = g + catalog.magnitudes[i] * reach * 0.12f
        if (g < reach && s < score) { score = s; best = Mark.Star(i) }
    }
    if (p.camera.fov < 46) catalog.deepSky.forEachIndexed { i, d -> val g = gap(p.moment.horizontal(d.direction)); if (g < reach * 0.8f && g < score) { score = g; best = Mark.Deep(i) } }
    return best
}
