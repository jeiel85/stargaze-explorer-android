package io.stargaze.explorer.ui.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.stargaze.explorer.astro.MoonState
import io.stargaze.explorer.astro.Night
import io.stargaze.explorer.astro.SkyWords
import io.stargaze.explorer.data.astro.MeteorShowerCalendar
import io.stargaze.explorer.data.remote.Forecast
import io.stargaze.explorer.data.remote.StargazingAdvisor
import io.stargaze.explorer.sky.Mark
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.ui.Act
import io.stargaze.explorer.ui.Choices
import io.stargaze.explorer.ui.Head
import io.stargaze.explorer.ui.Ink
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.SkyLight
import io.stargaze.explorer.ui.SkyModel
import io.stargaze.explorer.ui.Tonight
import io.stargaze.explorer.ui.Type
import io.stargaze.explorer.ui.Weather
import io.stargaze.explorer.ui.sky.time
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** When the stars come out tonight, what the clouds do, and what is worth looking for. */
@Composable
fun TonightPage(model: SkyModel, catalog: SkyCatalog, onFind: (Mark, Long) -> Unit, onPlace: () -> Unit, onReminder: (() -> Unit) -> Unit, onAbout: () -> Unit) {
    val ink = LocalInk.current
    val plan by model.tonight.collectAsState(); val place by model.place.collectAsState()
    val weather by model.weather.collectAsState(); val saved by model.settings.collectAsState()
    val t = plan; val set = saved
    Page(openSky = 0.34f) {
        if (t == null || set == null) return@Page
        Text("${SkyModel.format("M월 d일 밤", t.night.noon)} · ${place.name}", Modifier.defaultMinSize(minHeight = 44.dp).clickable(onClickLabel = "장소 바꾸기", onClick = onPlace).padding(vertical = 12.dp), style = Type.body, color = ink.quiet)
        Text(t.night.starsOut?.let { "별은 ${time(it)}부터" } ?: if (t.night.alwaysDark) "하루 내내 별이 떠 있어요" else if (t.night.sunset == null) "오늘은 해가 지지 않아요" else "밤에도 하늘이 환해요", style = Type.name, color = ink.star)
        val known = (weather as? Weather.Known)?.forecast
        Text(cloudLine(weather, t), Modifier.padding(top = 6.dp), style = Type.body, color = ink.quiet)
        if (weather is Weather.Unknown) Act("날씨 다시 받기") { model.retryWeather() }
        Spacer(Modifier.height(18.dp))
        NightBand(t, known, model.controller.chosenTime, Modifier.fillMaxWidth().height(168.dp)) { model.controller.chosenTime = it }
        Spacer(Modifier.height(10.dp))
        Text(moonLine(t), style = Type.small, color = ink.quiet)

        Gap()
        Head("맨눈에 보이는 행성")
        if (t.planets.isEmpty()) Text("오늘 밤에는 높이 뜨는 행성이 없어요.", Modifier.padding(top = 8.dp), style = Type.body, color = ink.quiet)
        for (p in t.planets) Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "하늘에서 찾기") { onFind(Mark.Wanderer(p.planet), p.showing.best) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val colour = if (set.redLight) ink.gold else Color(p.planet.color)
            Canvas(Modifier.size(38.dp)) { glow(colour, (3.6f - 0.75f * p.magnitude.toFloat()).coerceIn(1.6f, 6.6f).dp.toPx()) }
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(p.planet.korean, style = Type.head, color = ink.star)
                Text("${time(p.showing.from)}–${time(p.showing.to)} · ${time(p.showing.best)}에 ${SkyWords.place(p.showing.at)}", style = Type.small, color = ink.quiet)
            }
        }

        Gap()
        Head("이 밤의 별자리")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            for ((c, s) in t.figures) Column(Modifier.width(118.dp).clickable(onClickLabel = "하늘에서 찾기") { onFind(Mark.Figure(c.index), s.best) }, horizontalAlignment = Alignment.CenterHorizontally) {
                FigureChart(catalog, c, lit = true, Modifier.size(118.dp))
                Text(c.korean, style = Type.head, color = ink.star)
                Text("${time(s.best)} ${SkyWords.direction(s.at.azimuth)}", style = Type.small, color = ink.quiet)
            }
        }

        Gap()
        Head("다가오는 유성우")
        for (s in t.showers.take(4)) {
            val on = s.peak.key in set.subscribedEvents
            val late = MeteorShowerCalendar.reminderMillis(s.peak.peakMillis, TimeZone.getDefault()) <= System.currentTimeMillis()
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(38.dp)) { moon(s.moon, ink, 11.dp.toPx()) }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(s.peak.shower.name, style = Type.head, color = ink.star)
                    Text("${SkyModel.format("M월 d일 H시", s.peak.peakMillis)}쯤 · 시간당 최대 ${s.peak.shower.zhr}개 · ${moonShare(s.moon)}", style = Type.small, color = ink.quiet)
                }
                if (!late || on) Act(if (on) "알림 끄기" else "알림 받기", main = !on) {
                    if (on) model.setShowerReminder(s.peak, false)
                    else onReminder { if (model.setShowerReminder(s.peak, true)) model.notice.value = "가장 많이 떨어지는 날 저녁 7시에 알려 드릴게요." }
                }
            }
        }
        Text("시간당 개수는 어둡고 맑은 곳에서 유성이 머리 위로 떨어질 때의 값이에요. 실제로는 더 적게 보여요.", style = Type.small, color = ink.faint)

        Gap()
        Head("알림과 화면")
        Setting("맑은 밤 알림", "구름이 30% 아래인 밤에만 알려 드려요", set.alertEnabled) { on -> if (on) onReminder { model.setAlertEnabled(true) } else model.setAlertEnabled(false) }
        if (set.alertEnabled) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Choices((18..23).map { it to "${it}시" } + (set.alertHour to "${set.alertHour}시").takeIf { set.alertHour !in 18..23 }.let { listOfNotNull(it) }, set.alertHour) { model.setAlertHour(it) }
        }
        Setting("붉은 화면", "어둠에 익은 눈을 지켜 줘요", set.redLight) { model.setRedLight(it) }
        Text("둘레 밝기", Modifier.padding(top = 14.dp), style = Type.body, color = ink.star)
        Text("밝은 곳일수록 하늘에 별을 적게 그려요", style = Type.small, color = ink.quiet)
        Choices(SkyLight.entries.map { it to it.korean }, SkyLight.entries[set.skyLight], spacing = 30.dp) { model.setSkyLight(it) }
        var name by remember(set.nickname) { mutableStateOf(set.nickname) }
        Field("기록에 남길 이름", name, onChange = { if (it.length <= 20) name = it }, onDone = { model.setNickname(name) })
        // Leaving the page while still typing counts as done.
        val typed by rememberUpdatedState(name); val kept by rememberUpdatedState(set.nickname)
        DisposableEffect(Unit) { onDispose { if (typed != kept) model.setNickname(typed) } }
        Act("자료 출처와 개인정보", onClick = onAbout)
    }
}

private fun cloudLine(w: Weather, t: Tonight): String = when (w) {
    Weather.Loading -> "구름 예보를 받고 있어요"
    Weather.Unknown -> "구름 예보를 받지 못했어요. 하늘을 직접 확인해 주세요."
    is Weather.Known -> {
        val hours = t.night.starry
        val mean = w.forecast.meanCloud(hours.first, hours.last)
        if (mean == null) "이 밤의 구름 예보가 아직 없어요" else {
            val best = w.forecast.clearest(hours.first, hours.last)
            val now = System.currentTimeMillis()
            val cold = w.forecast.at(hours.last)?.temperature?.let { " 새벽 기온은 ${it.roundToInt()}°예요." }.orEmpty()
            val window = if (best?.cloudCover != null && mean - best.cloudCover > 15 && best.millis + Forecast.HOUR > now) " ${SkyModel.format("H시", best.millis)}쯤이 가장 맑아요." else ""
            "${StargazingAdvisor.cloudWords(mean)}. 밤새 구름 ${mean.roundToInt()}%.$window$cold"
        }
    }
}

private fun moonLine(t: Tonight): String {
    val share = (t.moon.illuminated * 100).roundToInt()
    val dark = t.night.dark?.let { d -> t.night.dawn?.let { "${time(d)}–${time(it)}에 가장 어두워요. " } }.orEmpty()
    return dark + when {
        t.moon.illuminated < 0.03 -> "달빛이 없는 밤이에요."
        t.moonUp.isEmpty() -> "${t.moon.korean}은 별이 뜨기 전에 져요."
        else -> "${t.moon.korean}(${share}%)이 ${t.moonUp.joinToString(", ") { "${time(it.first)}–${time(it.last)}" }}에 떠 있어요."
    }
}

private fun moonShare(m: MoonState) = when { m.illuminated < 0.2 -> "달빛 없음"; m.illuminated < 0.6 -> "달빛 조금"; else -> "달빛 밝음" }

/** Sunset to sunrise. The line is the Moon's path, the bars from above are cloud; sliding along it turns the sky behind. */
@Composable
private fun NightBand(t: Tonight, forecast: Forecast?, chosen: Long?, modifier: Modifier, onTime: (Long) -> Unit) {
    val ink = LocalInk.current; val measurer = rememberTextMeasurer(40)
    val from = (t.night.sunset ?: t.night.noon) - 2_400_000L; val to = (t.night.sunrise ?: t.night.nextNoon) + 2_400_000L
    val sun = remember(t) { (0..72).map { Night.sunAltitude(from + (to - from) * it / 72, t.night.site).toFloat() } }
    val path72 = remember(t) { (0..72).map { Night.moonAltitude(from + (to - from) * it / 72, t.night.site).toFloat() } }
    var width by remember { mutableFloatStateOf(1f) }
    fun at(x: Float) = from + ((to - from) * (x / width).coerceIn(0f, 1f)).toLong()
    var finger by remember { mutableFloatStateOf(0f) }
    val drag = rememberDraggableState { finger += it; onTime(at(finger)) }
    Canvas(
        modifier.semantics { contentDescription = "해 질 때부터 뜰 때까지. 구름과 달이 떠 있는 시각을 보여 줘요" }
            .draggable(drag, Orientation.Horizontal, onDragStarted = { finger = it.x; onTime(at(it.x)) })
            .pointerInput(t) { detectTapGestures { onTime(at(it.x)) } }
    ) {
        width = size.width
        val base = size.height - 26.dp.toPx()
        val night = ink.night; val day = lerp(ink.night, ink.quiet, 0.65f); val dusk = lerp(ink.night, ink.warn, 0.55f)
        fun tone(alt: Float) = if (alt > -4) lerp(dusk, day, ((alt + 4) / 8).coerceIn(0f, 1f)) else lerp(night, dusk, ((alt + 17) / 13).coerceIn(0f, 1f))
        drawRect(Brush.horizontalGradient(sun.map(::tone)), Offset(0f, base - 3.dp.toPx()), Size(size.width, 3.dp.toPx()))
        drawRect(Brush.horizontalGradient(sun.map { tone(it).copy(alpha = if (it > -12) 0.5f else 0.12f) }), size = Size(size.width, base))
        // Cloud hangs from the top: the longer the veil, the more of the sky it covers.
        val hours = forecast?.hours?.filter { it.cloudCover != null && it.millis in from - 2 * Forecast.HOUR..to + 2 * Forecast.HOUR }.orEmpty()
        if (hours.size > 1) {
            val ends = hours.map { Offset((it.millis + Forecast.HOUR / 2 - from).toFloat() / (to - from) * size.width, (it.cloudCover!! / 100).toFloat() * base * 0.9f) }
            clipRect(0f, 0f, size.width, base) {
                for ((share, alpha) in listOf(1f to 0.20f, 0.72f to 0.16f, 0.44f to 0.14f)) {
                    val veil = Path().apply {
                        moveTo(ends.first().x, 0f); lineTo(ends.first().x, ends.first().y * share)
                        for (i in 1 until ends.size) { val a = ends[i - 1]; val b = ends[i]; val m = (a.x + b.x) / 2; cubicTo(m, a.y * share, m, b.y * share, b.x, b.y * share) }
                        lineTo(ends.last().x, 0f); close()
                    }
                    drawPath(veil, ink.quiet.copy(alpha = alpha))
                }
            }
        }
        fun y(alt: Float) = base - (alt / 80f) * (base - 14.dp.toPx())
        val path = Path(); var down = true; var top = -1
        path72.forEachIndexed { i, a ->
            val x = size.width * i / 72
            if (a <= 0) down = true else { if (down) path.moveTo(x, y(a)) else path.lineTo(x, y(a)); down = false; if (top < 0 || a > path72[top]) top = i }
        }
        drawPath(path, ink.star.copy(alpha = 0.55f), style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round))
        if (top >= 0 && t.moon.illuminated > 0.02) {
            val r = 9.dp.toPx(); val c = Offset((size.width * top / 72).coerceIn(r, size.width - r), y(path72[top]).coerceAtLeast(r))
            drawContext.canvas.save(); drawContext.transform.translate(c.x - size.width / 2, c.y - size.height / 2); moon(t.moon, ink, r); drawContext.canvas.restore()
        }
        val cal = Calendar.getInstance().apply { timeInMillis = from; set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        while (cal.timeInMillis < to) {
            val h = cal.get(Calendar.HOUR_OF_DAY); val x = (cal.timeInMillis - from).toFloat() / (to - from) * size.width
            if (h % 3 == 0 && x > 8.dp.toPx() && x < size.width - 12.dp.toPx()) { val l = measurer.measure("${h}시", Type.small); drawText(l, ink.quiet, Offset((x - l.size.width / 2f).coerceIn(0f, size.width - l.size.width), base + 5.dp.toPx())) }
            cal.add(Calendar.HOUR_OF_DAY, 1)
        }
        val mark = chosen ?: System.currentTimeMillis()
        if (mark in from..to) { val x = (mark - from).toFloat() / (to - from) * size.width; drawLine(ink.gold, Offset(x, 0f), Offset(x, base), 1.5.dp.toPx()); drawCircle(ink.gold, 3.5.dp.toPx(), Offset(x, base)) }
    }
}

/** A disc lit as the Moon will be, seen from the northern hemisphere. */
fun DrawScope.moon(m: MoonState, ink: Ink, r: Float) {
    drawCircle(ink.faint.copy(alpha = 0.35f), r, center)
    val waxing = m.elongation < 180; val k = cos(Math.toRadians(m.elongation)).toFloat()   // 1 new, -1 full
    val lit = Path()
    for (i in 0..24) { val a = Math.PI * i / 24; val x = sin(a).toFloat() * r; val y = -cos(a).toFloat() * r; if (i == 0) lit.moveTo(center.x, center.y + y) else lit.lineTo(center.x + if (waxing) x else -x, center.y + y) }
    for (i in 24 downTo 0) { val a = Math.PI * i / 24; val x = sin(a).toFloat() * r * k; val y = -cos(a).toFloat() * r; lit.lineTo(center.x + if (waxing) x else -x, center.y + y) }
    lit.close(); drawPath(lit, ink.star)
}

fun DrawScope.glow(color: Color, r: Float, at: Offset = center) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), color.copy(alpha = 0.12f), Color.Transparent), at, r * 3f), r * 3f, at)
    drawCircle(lerp(color, Color.White, 0.5f).takeIf { color.green > 0.55f } ?: color, r * 0.72f, at)
}

@Composable
private fun Setting(title: String, about: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val ink = LocalInk.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = Type.body, color = ink.star); Text(about, style = Type.small, color = ink.quiet) }
        Switch(on, onChange, Modifier.semantics { contentDescription = title }, colors = SwitchDefaults.colors(checkedThumbColor = ink.night, checkedTrackColor = ink.gold, uncheckedThumbColor = ink.quiet, uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = ink.faint))
    }
}
