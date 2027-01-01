package io.stargaze.explorer.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.stargaze.explorer.astro.Vec3
import io.stargaze.explorer.sky.Constellation
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.Type
import kotlin.math.hypot

/**
 * Words laid over the living sky. The sky shows through at the top by [openSky] of the height and the
 * night thickens as the page scrolls up over it.
 */
@Composable
fun Page(openSky: Float, content: @Composable ColumnScope.() -> Unit) {
    val ink = LocalInk.current; val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val open = maxHeight * openSky
        Box(Modifier.fillMaxSize().drawBehind {
            val edge = (open.toPx() - scroll.value).coerceAtLeast(0f) / size.height
            drawRect(Brush.verticalGradient(0f to ink.night.copy(alpha = 0.10f + 0.74f * (1 - edge / openSky.coerceAtLeast(0.01f)).coerceIn(0f, 1f)), (edge * 0.75f).coerceIn(0.001f, 0.97f) to ink.night.copy(alpha = 0.55f), (edge + 0.10f).coerceIn(0.002f, 1f) to ink.night.copy(alpha = 0.90f)))
        })
        Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(open))
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 24.dp), content = content)
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
fun Gap() = Spacer(Modifier.height(38.dp))

/** A line to write on. */
@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, lines: Int = 1, onDone: () -> Unit = {}) {
    val ink = LocalInk.current; val focus = LocalFocusManager.current
    var on by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(label, style = Type.small, color = if (on) ink.gold else ink.faint)
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().semantics { contentDescription = label }
                .onFocusChanged { if (on && !it.isFocused) onDone(); on = it.isFocused }
                .drawBehind { drawLine(if (on) ink.gold else ink.rule, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .padding(vertical = 10.dp),
            textStyle = Type.body.copy(color = ink.star), cursorBrush = SolidColor(ink.gold), singleLine = lines == 1, minLines = lines,
            keyboardOptions = KeyboardOptions(imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
    }
}

/** A constellation's stars as they stand in the sky, north up, with the fainter stars around them. */
private class Chart(val stars: FloatArray, val colours: IntArray, val lines: FloatArray)

private fun chartOf(catalog: SkyCatalog, c: Constellation): Chart {
    val fwd = c.direction
    val right = Vec3(0.0, 0.0, 1.0).cross(fwd).let { if (it.length < 1e-6) Vec3(1.0, 0.0, 0.0) else it.unit() }    // east, drawn to the left
    val up = fwd.cross(right)
    val reach = Math.toRadians((c.radius * 1.28).coerceAtLeast(3.5)); val half = 2 * Math.tan(reach / 2)
    fun flat(v: Vec3): Pair<Float, Float> { val k = 2 / (1 + v.dot(fwd)) / half; return (-v.dot(right) * k).toFloat() to (-v.dot(up) * k).toFloat() }
    val own = c.stars.toHashSet(); val s = ArrayList<Float>(); val col = ArrayList<Int>()
    val near = Math.cos(reach * 1.35)
    for (i in 0 until catalog.size) {
        if (catalog.magnitudes[i] > 5.6f && i !in own) { if (catalog.magnitudes[i] > 6f) break; continue }
        val v = catalog.direction(i); if (v.dot(fwd) < near) continue
        val (x, y) = flat(v); if (x < -1 || x > 1 || y < -1 || y > 1) continue
        s += x; s += y; s += if (i in own) catalog.magnitudes[i].coerceAtMost(4.4f) else catalog.magnitudes[i] + 0.8f
        val k = SkyCatalog.starColour(catalog.colours[i]); col += Color(k[0], k[1], k[2]).value.shr(32).toInt()
    }
    val l = FloatArray(c.segments.size * 2)
    c.segments.forEachIndexed { i, star -> val (x, y) = flat(catalog.direction(star)); l[i * 2] = x; l[i * 2 + 1] = y }
    return Chart(s.toFloatArray(), col.toIntArray(), l)
}

private val charts = HashMap<String, Chart>()

@Composable
fun FigureChart(catalog: SkyCatalog, c: Constellation, lit: Boolean, modifier: Modifier = Modifier) {
    val ink = LocalInk.current
    val chart = remember(c) { charts.getOrPut(c.id) { chartOf(catalog, c) } }
    Canvas(modifier) {
        val r = size.minDimension / 2; fun at(x: Float, y: Float) = Offset(center.x + x * r, center.y + y * r)
        val l = chart.lines
        for (i in l.indices step 4) {
            val a = at(l[i], l[i + 1]); val b = at(l[i + 2], l[i + 3]); val d = b - a; val len = hypot(d.x, d.y); val gap = 4.dp.toPx()
            if (len < gap * 2.4f) continue
            drawLine(if (lit) ink.gold.copy(alpha = 0.85f) else ink.quiet.copy(alpha = 0.34f), a + d * (gap / len), b - d * (gap / len), (if (lit) 1.1f else 0.8f).dp.toPx(), StrokeCap.Round)
        }
        val s = chart.stars; val red = ink.star.blue < 0.5f
        for (i in chart.colours.indices) {
            val m = s[i * 3 + 2]; val size = (2.9f - 0.48f * m).coerceIn(0.45f, 3.4f).dp.toPx()
            val colour = if (red) ink.star else Color(chart.colours[i])
            val p = at(s[i * 3], s[i * 3 + 1])
            if (m < 2.2f) drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = 0.42f), Color.Transparent), p, size * 3.2f), size * 3.2f, p)
            drawCircle(colour, size, p, alpha = (1.25f - 0.16f * m).coerceIn(0.22f, 1f) * if (lit) 1f else 0.8f)
        }
    }
}
