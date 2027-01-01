package io.stargaze.explorer.ui.sky

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.stargaze.explorer.astro.Night
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.sky.SkyController
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.SkyModel
import io.stargaze.explorer.ui.Type
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/**
 * Hours on a thread. Dragging it turns the sky. The thread glows where the night is dark and fades
 * where the Sun is up.
 */
@Composable
fun TimeRuler(controller: SkyController, site: Site, modifier: Modifier = Modifier) {
    val ink = LocalInk.current
    val measurer = rememberTextMeasurer(0)
    val labels = remember { HashMap<Int, TextLayoutResult>() }
    val darkness = remember(site) { HashMap<Long, Float>() }
    val where by rememberUpdatedState(site)
    fun shownNow() = controller.picture?.moment?.millis ?: controller.chosenTime ?: System.currentTimeMillis()
    val hourPx = with(LocalDensity.current) { 62.dp.toPx() }
    val drag = rememberDraggableState { dx -> controller.chosenTime = (controller.chosenTime ?: System.currentTimeMillis()) - (dx / hourPx * HOUR).toLong() }
    Canvas(
        modifier.fillMaxWidth().height(52.dp)
            .draggable(drag, Orientation.Horizontal)
            .semantics {
                contentDescription = "시각 눈금"; stateDescription = SkyModel.format("M월 d일 H시 m분", shownNow())
                progressBarRangeInfo = ProgressBarRangeInfo(0f, -12f..12f)
                setProgress { h -> controller.chosenTime = shownNow() + (h * HOUR).toLong(); true }
            }
    ) {
        val hourWidth = hourPx
        val t = shownNow()
        val y = 15.dp.toPx(); val span = size.width / 2 / hourWidth * HOUR
        fun dark(at: Long) = darkness.getOrPut(at / TEN) { ((-2.0 - Night.sunAltitude(at / TEN * TEN, where)) / 14.0).coerceIn(0.0, 1.0).toFloat() }
        var s = ((t - span) / TEN).toLong() * TEN
        while (s < t + span) {
            val x = center.x + (s - t) / HOUR.toFloat() * hourWidth
            val d = dark(s); val edge = 1 - abs(x - center.x) / center.x
            drawLine(lerp(ink.faint, ink.gold, d).copy(alpha = (0.35f + 0.55f * d) * edge.coerceIn(0f, 1f)), Offset(x, y), Offset(x + hourWidth / 6, y), (0.8f + 0.9f * d).dp.toPx())
            s += TEN
        }
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = (t - span).toLong(); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        while (cal.timeInMillis < t + span) {
            val x = center.x + (cal.timeInMillis - t) / HOUR.toFloat() * hourWidth; val h = cal.get(Calendar.HOUR_OF_DAY)
            val a = (1.15f * (1 - abs(x - center.x) / center.x)).coerceIn(0f, 1f)
            drawLine(ink.quiet.copy(alpha = 0.6f * a), Offset(x, y - 3.dp.toPx()), Offset(x, y + 3.dp.toPx()), 1.dp.toPx())
            val label = labels.getOrPut(h) { measurer.measure("${h}시", Type.small) }
            drawText(label, ink.quiet.copy(alpha = a), Offset(x - label.size.width / 2f, y + 9.dp.toPx()))
            cal.add(Calendar.HOUR_OF_DAY, 1)
        }
        drawLine(ink.star, Offset(center.x, y - 8.dp.toPx()), Offset(center.x, y + 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
    }
}

private const val HOUR = 3_600_000L
private const val TEN = 600_000L
