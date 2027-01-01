package io.stargaze.explorer.ui.sky

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.stargaze.explorer.astro.Horizontal
import io.stargaze.explorer.astro.SkyWords
import io.stargaze.explorer.astro.norm360
import io.stargaze.explorer.astro.showingJ2000
import io.stargaze.explorer.astro.Night
import io.stargaze.explorer.sky.Constellation
import io.stargaze.explorer.sky.Mark
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.sky.SkyController
import io.stargaze.explorer.sky.direction
import io.stargaze.explorer.sky.title
import io.stargaze.explorer.ui.Act
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.SkyModel
import io.stargaze.explorer.ui.Type
import kotlinx.coroutines.delay

/** Controls drawn over the sky: place and time above, what is in view below, and the hours. */
@Composable
fun SkyScreen(
    model: SkyModel, catalog: SkyCatalog, canAim: Boolean, needsCalibration: () -> Boolean, story: Constellation?,
    onStory: (Constellation?) -> Unit, onRecord: (String) -> Unit, onPlace: () -> Unit, onTime: () -> Unit,
) {
    val c = model.controller; val ink = LocalInk.current
    val place by model.place.collectAsState()
    var head by remember { mutableIntStateOf(0) }; var words by remember { mutableIntStateOf(0) }; var hours by remember { mutableIntStateOf(0) }      // heights of the controls, kept clear of names
    Box(Modifier.fillMaxSize()) {
        SkyLabels(c, catalog, { head }, { words + hours })
        Box(Modifier.fillMaxSize().skyGestures(c, catalog))
        Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(ink.night.copy(alpha = 0.55f), Color.Transparent))))

        Row(Modifier.fillMaxWidth().onSizeChanged { head = it.height }.statusBarsPadding().padding(start = 22.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(place.name, Modifier.defaultMinSize(minHeight = 40.dp).clickable(onClickLabel = "장소 바꾸기", onClick = onPlace).padding(top = 10.dp), style = Type.head, color = ink.star, maxLines = 1)
                ShownTime(model, onTime)
            }
            if (canAim) Act(if (c.aiming) "손으로 보기" else "하늘로 들기", main = !c.aiming) { c.aim(!c.aiming) }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to ink.night.copy(alpha = 0.55f), 1f to ink.night.copy(alpha = 0.86f))).padding(top = 56.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedContent(story, transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(200)) }, label = "story") { s ->
                if (s != null) Story(model, catalog, s, { words = it }, onClose = { onStory(null) }, onRecord) else InView(model, catalog, needsCalibration, { words = it }, onStory, onRecord)
            }
            Box(Modifier.onSizeChanged { hours = it.height }) { TimeRuler(c, place.site) }
        }
    }
    BackHandler(story != null) { onStory(null) }
    BackHandler(story == null && (c.picked != null || c.wanted != null)) { c.picked = null; c.stopSeeking() }
}

@Composable
private fun ShownTime(model: SkyModel, onTime: () -> Unit) {
    val ink = LocalInk.current; val c = model.controller; val away by model.visiting.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(5_000) } }
    val live = c.chosenTime == null
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(SkyModel.format("M월 d일 (E) H:mm", c.chosenTime ?: now), Modifier.alignByBaseline().clickable(onClickLabel = "날짜 고르기", onClick = onTime).padding(vertical = 8.dp), style = Type.body, color = ink.quiet)
        if (away != null) Act("내 하늘로", Modifier.alignByBaseline()) { model.comeBack() } else if (live) Text("지금", Modifier.alignByBaseline(), style = Type.small, color = ink.gold) else Act("지금으로", Modifier.alignByBaseline()) { c.chosenTime = null }
    }
}

private fun Modifier.skyGestures(c: SkyController, catalog: SkyCatalog) = pointerInput(catalog) {
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false)
        val tracker = VelocityTracker(); tracker.addPosition(first.uptimeMillis, first.position)
        var moved = false; var total = Offset.Zero; var fingers = 1
        do {
            val e = awaitPointerEvent()
            fingers = maxOf(fingers, e.changes.count { it.pressed })
            val zoom = e.calculateZoom(); val pan = e.calculatePan(); total += pan
            if (!moved && (total.getDistance() > viewConfiguration.touchSlop || fingers > 1)) { moved = true; c.picked = null }
            if (moved) {
                if (zoom != 1f) c.zoom(zoom)
                if (pan != Offset.Zero && e.calculateCentroid() != Offset.Unspecified) c.drag(pan.x, pan.y, size.height.toFloat())
            }
            e.changes.forEach { if (it.pressed) tracker.addPosition(it.uptimeMillis, it.position); if (it.positionChanged()) it.consume() }
        } while (e.changes.any { it.pressed })
        if (!moved) {
            val p = c.picture ?: return@awaitEachGesture
            c.picked = markAt(first.position, size.width.toFloat(), size.height.toFloat(), 30.dp.toPx(), p, catalog)
        } else if (fingers == 1) tracker.calculateVelocity().let { c.fling(it.x, it.y, size.height.toFloat()) }
    }
}

/** The name of whatever stands in the middle, or of what was tapped. */
@Composable
private fun InView(model: SkyModel, catalog: SkyCatalog, needsCalibration: () -> Boolean, onHeight: (Int) -> Unit, onStory: (Constellation?) -> Unit, onRecord: (String) -> Unit) {
    val c = model.controller; val ink = LocalInk.current
    val picked = c.picked; val wanted = c.wanted
    val figure = c.focus.takeIf { it >= 0 }?.let { catalog.constellations[it] }
    Column(Modifier.fillMaxWidth().heightIn(min = 148.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        Column(Modifier.fillMaxWidth().onSizeChanged { onHeight(it.height) }, horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                wanted != null -> {
                    Text("${wanted.title(catalog)} 쪽으로 돌려 보세요", style = Type.head, color = ink.star, textAlign = TextAlign.Center)
                    Act("그만 찾기") { c.stopSeeking() }
                }
                picked != null && picked !is Mark.Figure -> Picked(model, catalog, picked, onStory)
                figure != null -> AnimatedContent(figure, transitionSpec = { fadeIn(tween(700, 150)) togetherWith fadeOut(tween(200)) }, label = "figure") { f ->
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(f.korean, style = Type.name, color = ink.gold)
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            Act("이야기", main = true) { onStory(f) }
                            Act("기록하기") { onRecord(f.korean) }
                        }
                    }
                }
                else -> Text(
                    if (c.aiming && needsCalibration()) "방향이 어긋나 보이면 기기를 8자로 몇 번 돌려 주세요" else if (c.aiming) "별자리 쪽으로 천천히 돌려 보세요" else "끌어서 하늘을 둘러보세요",
                    Modifier.padding(horizontal = 32.dp, vertical = 18.dp), style = Type.body, color = ink.quiet, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Picked(model: SkyModel, catalog: SkyCatalog, m: Mark, onStory: (Constellation?) -> Unit) {
    val ink = LocalInk.current; val c = model.controller
    val moment = c.picture?.moment ?: return
    val lines = ArrayList<String>()
    var figure: Constellation? = null
    when (m) {
        is Mark.Star -> {
            val n = catalog.nameOf[m.index]; figure = n?.let { catalog[it.constellation] }
            if (n != null && n.note.isNotEmpty()) lines += n.note
            lines += listOfNotNull(figure?.let { "${it.korean} ${n?.bayer.orEmpty()}".trim() }, "%.1f등급".format(catalog.magnitudes[m.index])).joinToString(" · ")
        }
        is Mark.Wanderer -> moment.planets.getValue(m.planet).second.let { lines += "%.1f등급 · 지구에서 %.2f천문단위".format(it.magnitude, it.distanceAu) }
        is Mark.Deep -> catalog.deepSky[m.index].let { lines += it.about; lines += "${it.kind.korean} · ${it.id} · %.1f등급".format(it.magnitude) }
        Mark.Moon -> lines += "${moment.moonState.korean} · ${(moment.moonState.illuminated * 100).toInt()}%% 밝음 · %,d km".format((moment.moonState.distanceKm / 100).toInt() * 100)
        Mark.Sun, is Mark.Figure -> Unit
    }
    lines += SkyWords.place(Horizontal.of(m.direction(moment, catalog)))
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(m.title(catalog), style = Type.title, color = ink.gold, textAlign = TextAlign.Center)
        for (l in lines) Text(l, style = Type.small, color = ink.quiet, textAlign = TextAlign.Center)
        figure?.let { f -> Act("${f.korean} 이야기") { c.picked = null; onStory(f) } } ?: Spacer(Modifier.height(16.dp))
    }
}

/** A constellation's page: the sky stays open above it. */
@Composable
private fun Story(model: SkyModel, catalog: SkyCatalog, f: Constellation, onHeight: (Int) -> Unit, onClose: () -> Unit, onRecord: (String) -> Unit) {
    val ink = LocalInk.current; val c = model.controller
    val place by model.place.collectAsState(); val logs by model.logs.collectAsState()
    val shown = c.chosenTime ?: System.currentTimeMillis()
    val night = remember(place, shown / 3_600_000L) { Night.around(shown, place.site) }
    val showing = remember(night, f) { night.showingJ2000(f.direction, 15.0) }
    val records = logs.count { catalog.named(it.constellationName) === f }
    Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().heightIn(max = 330.dp).onSizeChanged { onHeight(it.height) }.verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        Text(f.korean, style = Type.name, color = ink.gold)
        Text("${f.latin} · ${f.id}", style = Type.small, color = ink.quiet)
        Spacer(Modifier.height(10.dp))
        Text(f.about, style = Type.body, color = ink.star)
        Spacer(Modifier.height(12.dp))
        val bright = f.stars.filter { catalog.nameOf[it]?.korean?.isNotEmpty() == true }.sortedBy { catalog.magnitudes[it] }.take(4)
        if (bright.isNotEmpty()) Line("밝은 별", bright.joinToString(" · ") { "${catalog.nameOf.getValue(it).korean} %.1f".format(catalog.magnitudes[it]) })
        val deep = catalog.deepSky.filter { it.direction.angleTo(f.direction) < f.radius && catalog.nearest(it.direction, 12.0) === f }
        if (deep.isNotEmpty()) Line("함께 볼 것", deep.joinToString(" · ") { it.korean })
        Line(
            "보이는 때", when {
                !f.rises(place.site.latitude) -> "${place.name}에서는 지평선 위로 제대로 떠오르지 않아요"
                showing == null -> "이날 밤에는 낮게 지나가요. ${bestMonth(f)}월 저녁에 높이 떠요"
                else -> "${time(showing.from)}–${time(showing.to)}, ${time(showing.best)}에 가장 높이 ${SkyWords.direction(showing.at.azimuth)}"
            }
        )
        if (records > 0) Line("내 기록", "${records}번")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            val up = c.picture?.moment?.horizontal(f.direction)?.z ?: 1.0
            if (showing != null && up < 0.2) Act("떠 있는 때로", main = true) { c.chosenTime = showing.best; c.lookAt(Mark.Figure(f.index), catalog, storyFov(f), STORY_LIFT) }
            Act("기록하기", main = up >= 0.2) { onRecord(f.korean) }
            Act("닫기", onClick = onClose)
        }
    }
}

@Composable
private fun Line(label: String, text: String) {
    val ink = LocalInk.current
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, Modifier.padding(end = 14.dp).widthIn(min = 62.dp), style = Type.small, color = ink.faint)
        Text(text, style = Type.small, color = ink.star)
    }
}

const val STORY_LIFT = 0.20f
fun storyFov(f: Constellation) = (f.radius * 4.6).coerceIn(26.0, 84.0).toFloat()

/** Month in which the constellation stands south at nine in the evening. */
internal fun bestMonth(f: Constellation): Int {
    // Nine in the evening is nine hours past noon, so the meridian shows the Sun's right ascension plus 135 degrees.
    val sun = f.centre.ra - 135.0
    // The Sun stands at 280 degrees on New Year's Day and moves about 30 a month.
    return (norm360(sun - 280.0) / 30.0).toInt().coerceAtMost(11) + 1
}

internal fun time(millis: Long) = SkyModel.format("H:mm", millis)
