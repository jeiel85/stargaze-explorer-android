package io.stargaze.explorer.ui.pages

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.stargaze.explorer.astro.Equatorial
import io.stargaze.explorer.astro.Night
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.data.model.PlaceReview
import io.stargaze.explorer.data.model.StargazingPlace
import io.stargaze.explorer.data.remote.Forecast
import io.stargaze.explorer.ui.Act
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.SkyModel
import io.stargaze.explorer.ui.Type
import kotlin.math.roundToInt

/** Dark places to go, with tonight's cloud over each. The clearest comes first. */
@Composable
fun PlacesPage(model: SkyModel, onSky: (StargazingPlace) -> Unit) {
    val ink = LocalInk.current; val context = LocalContext.current
    val places by model.places.collectAsState(); val reviews by model.reviews.collectAsState()
    val here by model.place.collectAsState(); val clouds by model.placeWeather.collectAsState(); val plan by model.tonight.collectAsState()
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(places.size) { model.loadPlaceWeather() }
    val night = plan?.night
    fun cloud(p: StargazingPlace) = night?.let { n -> clouds[p.id]?.meanCloud(n.starry.first, n.starry.last) }
    val sorted = remember(places, clouds, night) { places.sortedWith(compareBy<StargazingPlace> { cloud(it) ?: 999.0 }.thenBy { it.id }) }
    Box(Modifier.fillMaxSize().background(ink.night.copy(alpha = 0.80f)), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 48.dp)) {
            item {
                Text("별 보러 가는 곳", style = Type.name, color = ink.star)
                Text(if (clouds.isEmpty()) "오늘 밤 구름 예보를 받으면 맑은 곳부터 보여 드려요" else "오늘 밤 구름이 적은 곳부터예요", style = Type.body, color = ink.quiet)
            }
            items(sorted, key = { it.id }) { p ->
                val share = cloud(p); val isOpen = open == p.id
                Column(Modifier.fillMaxWidth().clickable(onClickLabel = if (isOpen) "접기" else "펼치기") { open = if (isOpen) null else p.id }.padding(vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(p.name, Modifier.weight(1f), style = Type.title, color = ink.star)
                        Text(share?.let { "구름 ${it.roundToInt()}%" } ?: "", style = Type.small, color = ink.gold)
                    }
                    Text(listOf("${distanceKm(here.site, Site(p.latitude, p.longitude)).roundToInt()} km", p.altitude).filter { it.isNotBlank() }.joinToString(" · ").let { if (here.followsDevice) it else p.altitude }, style = Type.small, color = ink.quiet)
                    if (night != null) CloudThread(night, clouds[p.id])
                    if (isOpen) Opened(model, p, reviews.filter { it.placeId == p.id }, onSky) {
                        val map = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("${p.address} ${p.name}")))
                        try { context.startActivity(map) } catch (e: ActivityNotFoundException) { model.notice.value = "지도 앱이 없어요" }
                    }
                }
            }
        }
    }
}

/** The night as one line: bright where the sky is clear. */
@Composable
private fun CloudThread(night: Night, forecast: Forecast?) {
    val ink = LocalInk.current; val from = night.starry.first; val to = night.starry.last
    Canvas(Modifier.padding(top = 10.dp).fillMaxWidth().height(4.dp)) {
        val hours = forecast?.hours?.filter { it.cloudCover != null && it.millis + Forecast.HOUR > from && it.millis < to }.orEmpty()
        if (hours.isEmpty()) drawRect(ink.rule, Offset(0f, size.height / 2), Size(size.width, 1f))
        for (h in hours) {
            val a = ((h.millis - from).toFloat() / (to - from)).coerceAtLeast(0f) * size.width; val b = ((h.millis + Forecast.HOUR - from).toFloat() / (to - from)).coerceAtMost(1f) * size.width
            drawRect(ink.gold.copy(alpha = 0.10f + 0.85f * (1 - h.cloudCover!!.toFloat() / 100)), Offset(a, 0f), Size((b - a - 1.5.dp.toPx()).coerceAtLeast(1f), size.height))
        }
    }
}

@Composable
private fun Opened(model: SkyModel, p: StargazingPlace, reviews: List<PlaceReview>, onSky: (StargazingPlace) -> Unit, onMap: () -> Unit) {
    val ink = LocalInk.current
    var writing by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }; var rating by rememberSaveable { mutableFloatStateOf(4f) }
    Column(Modifier.padding(top = 14.dp)) {
        Text(p.description, style = Type.body, color = ink.star)
        Text(p.tip, Modifier.padding(top = 8.dp), style = Type.body, color = ink.quiet)
        Text(p.address, Modifier.padding(top = 8.dp), style = Type.small, color = ink.quiet)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { Act("이곳 하늘 보기", main = true) { onSky(p) }; Act("지도에서 찾기", onClick = onMap); if (!writing) Act("다녀온 후기") { writing = true } }
        if (writing) {
            Stars(rating) { rating = it }
            Field("후기 (이 기기에만 남아요)", text, { text = it }, lines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Act("남기기", main = true, enabled = text.isNotBlank()) { model.addReview(p.id, text, rating); text = ""; writing = false }
                Act("그만두기") { text = ""; writing = false }
            }
        }
        for (r in reviews) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Stars(r.rating); Text(r.content, style = Type.body, color = ink.star)
                Text("${r.authorName} · ${SkyModel.format("yyyy.M.d", r.timestamp)}", style = Type.small, color = ink.faint)
            }
            Act("지우기") { model.deleteReview(r) }
        }
    }
}

/** Great-circle distance on a round Earth, close enough for "how far is it". */
internal fun distanceKm(a: Site, b: Site): Double = Math.toRadians(Equatorial(a.longitude, a.latitude).toVec().angleTo(Equatorial(b.longitude, b.latitude).toVec())) * 6371.0
