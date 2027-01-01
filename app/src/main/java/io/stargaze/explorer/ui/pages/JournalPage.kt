package io.stargaze.explorer.ui.pages

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.data.model.City
import io.stargaze.explorer.data.model.ObservationLog
import io.stargaze.explorer.data.remote.roundCoordinate
import io.stargaze.explorer.data.model.PlaceCatalog
import io.stargaze.explorer.data.photo.JournalPhotoStore
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.ui.Act
import io.stargaze.explorer.ui.Choices
import io.stargaze.explorer.ui.LocalInk
import io.stargaze.explorer.ui.SkyModel
import io.stargaze.explorer.ui.Type
import kotlinx.coroutines.launch
import java.io.File

/** What was seen, newest first. Each entry can open the sky of its own night. */
@Composable
fun JournalPage(model: SkyModel, catalog: SkyCatalog, onWrite: () -> Unit, onEdit: (ObservationLog) -> Unit, onSky: (ObservationLog) -> Unit) {
    val ink = LocalInk.current
    val logs by model.logs.collectAsState()
    var open by rememberSaveable { mutableStateOf<Int?>(null) }
    var erase by remember { mutableStateOf<ObservationLog?>(null) }
    Box(Modifier.fillMaxSize().background(ink.night.copy(alpha = 0.80f)), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(top = 22.dp, bottom = 48.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("관측 일기", Modifier.weight(1f), style = Type.name, color = ink.star)
                    Act("쓰기", main = true, onClick = onWrite)
                }
            }
            if (logs.isEmpty()) item {
                Text("하늘에서 찾은 별자리를 적어 두면 여기에 모여요. 나중에 그날 그 시각의 하늘을 다시 볼 수 있어요.", Modifier.padding(horizontal = 24.dp, vertical = 16.dp), style = Type.body, color = ink.quiet)
            }
            items(logs, key = { it.id }) { log -> Entry(catalog, log, open == log.id, { open = if (open == log.id) null else log.id }, { onSky(log) }, { onEdit(log) }, { erase = log }) }
        }
    }
    erase?.let { log ->
        AlertDialog(
            onDismissRequest = { erase = null }, containerColor = ink.night,
            title = { Text("이 기록을 지울까요?", style = Type.head) }, text = { Text("${log.date} ${log.constellationName} 기록과 사진이 지워지고 되돌릴 수 없어요.", style = Type.body, color = ink.quiet) },
            confirmButton = { Act("지우기", main = true) { model.deleteEntry(log); erase = null } }, dismissButton = { Act("두기") { erase = null } },
        )
    }
}

@Composable
private fun Entry(catalog: SkyCatalog, log: ObservationLog, open: Boolean, onToggle: () -> Unit, onSky: () -> Unit, onEdit: () -> Unit, onErase: () -> Unit) {
    val ink = LocalInk.current; val context = LocalContext.current
    val figure = remember(log.constellationName) { catalog.named(log.constellationName) }
    val photo = remember(log.photoUri) { JournalPhotoStore.resolve(context.filesDir, log.photoUri) }
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "접기" else "펼치기", onClick = onToggle).padding(vertical = 14.dp)) {
        photo?.let { Photo(it, Modifier.fillMaxWidth().aspectRatio(1.5f), "${log.constellationName} 사진") }
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (figure != null) FigureChart(catalog, figure, lit = true, Modifier.size(84.dp)) else Spacer(Modifier.size(84.dp))
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(figure?.korean ?: log.constellationName, style = Type.title, color = ink.star)
                Text("${log.date} ${log.time}", style = Type.small, color = ink.quiet)
                Text(listOf(log.location, log.weather).filter { it.isNotBlank() }.joinToString(" · "), style = Type.small, color = ink.quiet)
                Stars(log.rating, Modifier.padding(top = 4.dp))
            }
        }
        if (log.notes.isNotBlank()) Text(log.notes, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = Type.body, color = ink.star, maxLines = if (open) Int.MAX_VALUE else 3)
        if (open) Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Act("그날 하늘 보기", main = true, onClick = onSky); Act("고치기", onClick = onEdit); Act("지우기", onClick = onErase)
        }
    }
}

/** A photo that melts into the night at its lower edge. */
@Composable
private fun Photo(file: File, modifier: Modifier, about: String) {
    val red = LocalInk.current.star.blue < 0.5f
    AsyncImage(
        file, about,
        modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent(); drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.10f to Color.Black, 0.72f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        },
        contentScale = ContentScale.Crop,
        colorFilter = if (red) ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(.3f, .5f, .2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))) else null,
    )
}

/** One to five stars; tapping picks when [onPick] is given. */
@Composable
fun Stars(rating: Float, modifier: Modifier = Modifier, onPick: ((Float) -> Unit)? = null) {
    val ink = LocalInk.current
    Row(modifier.semantics { contentDescription = "별점 ${rating.toInt()}" }) {
        for (i in 1..5) Text(
            "★", (if (onPick != null) Modifier.size(44.dp).clickable(onClickLabel = "${i}점") { onPick(i.toFloat()) }.padding(top = 8.dp) else Modifier.padding(end = 2.dp)),
            style = if (onPick != null) Type.title else Type.small, color = if (i <= rating) ink.gold else ink.faint.copy(alpha = 0.5f), textAlign = TextAlign.Center,
        )
    }
}

private val WEATHER = listOf("맑음", "구름조금", "구름많음", "안개")

/** What the editor starts from. */
data class Draft(val original: ObservationLog?, val figure: String, val at: Long, val location: String, val site: Site?)

/** Keeps a draft through the death of the process. Only plain values go into the saved state. */
internal val DraftSaver = Saver<Draft?, ArrayList<Any?>>(
    save = { d ->
        d?.run {
            arrayListOf<Any?>(figure, at, location, site?.latitude, site?.longitude).apply {
                original?.let { addAll(listOf(it.id, it.constellationName, it.date, it.time, it.location, it.notes, it.rating, it.weather, it.photoUri, it.isSynced, it.observerName, it.timestamp, it.latitude, it.longitude)) }
            }
        }
    },
    restore = { v ->
        val site = (v[3] as Double?)?.let { Site(it, v[4] as Double) }
        val original = if (v.size == 5) null else ObservationLog(
            v[5] as Int, v[6] as String, v[7] as String, v[8] as String, v[9] as String, v[10] as String, v[11] as Float, v[12] as String,
            v[13] as String?, v[14] as Boolean, v[15] as String, v[16] as Long, v[17] as Double?, v[18] as Double?,
        )
        Draft(original, v[0] as String, v[1] as Long, v[2] as String, site)
    },
)

/** Opens a saved entry for editing, with the position it was written at if it has one. */
internal fun draftOf(log: ObservationLog): Draft {
    val lat = log.latitude; val lng = log.longitude
    return Draft(log, log.constellationName, log.timestamp, log.location, if (lat != null && lng != null) Site(lat, lng) else null)
}

/** The entry as seen from [site], kept rounded: enough to show the same sky, not enough to find a door. */
internal fun ObservationLog.seenFrom(site: Site?) = copy(latitude = site?.latitude?.let(::roundCoordinate), longitude = site?.longitude?.let(::roundCoordinate))

/** The draft's own position, unless another place was typed; then a listed place of that name, or none. */
internal fun siteOf(location: String, draft: Draft): Site? =
    if (location == draft.location) draft.site
    else City.ALL.find { it.name == location }?.let { Site(it.latitude, it.longitude) } ?: PlaceCatalog.ALL.find { it.name == location }?.let { Site(it.latitude, it.longitude) }

@Composable
fun EntryEditor(model: SkyModel, catalog: SkyCatalog, draft: Draft, onTime: (Long, (Long) -> Unit) -> Unit, onClose: () -> Unit) {
    val ink = LocalInk.current; val context = LocalContext.current; val scope = rememberCoroutineScope()
    val o = draft.original
    var figure by rememberSaveable { mutableStateOf(draft.figure) }
    var at by rememberSaveable { mutableLongStateOf(draft.at) }
    var location by rememberSaveable { mutableStateOf(o?.location ?: draft.location) }
    var notes by rememberSaveable { mutableStateOf(o?.notes.orEmpty()) }
    var rating by rememberSaveable { mutableFloatStateOf(o?.rating ?: 3f) }
    var weather by rememberSaveable { mutableStateOf(o?.weather ?: WEATHER[0]) }
    var photo by rememberSaveable { mutableStateOf(o?.photoUri) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(draft.figure.isEmpty()) }

    fun attach(name: String?) { if (photo != null && photo != o?.photoUri) model.discardPhoto(photo); photo = name }
    fun close() { if (photo != null && photo != o?.photoUri) model.discardPhoto(photo); onClose() }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val name = pending; pending = null
        if (ok && JournalPhotoStore.resolve(context.filesDir, name) != null) attach(name) else model.discardPhoto(name)
    }
    val album = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch { JournalPhotoStore.importFromUri(context, uri)?.let(::attach) ?: run { model.notice.value = "사진을 불러오지 못했어요" } }
    }
    BackHandler { if (choosing && figure.isNotEmpty()) choosing = false else close() }
    Box(Modifier.fillMaxSize().background(ink.night.copy(alpha = 0.95f)).clickable(enabled = false) {}, contentAlignment = Alignment.TopCenter) {
        if (choosing) FigurePicker(catalog, onClose = { if (figure.isEmpty()) close() else choosing = false }) { figure = it; choosing = false }
        else Column(Modifier.widthIn(max = 640.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp)) {
            val f = catalog.named(figure)
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "별자리 바꾸기") { choosing = true }, verticalAlignment = Alignment.CenterVertically) {
                if (f != null) FigureChart(catalog, f, lit = true, Modifier.size(104.dp))
                Column(Modifier.padding(start = 16.dp)) { Text(f?.korean ?: figure, style = Type.name, color = ink.gold); Text("눌러서 바꾸기", style = Type.small, color = ink.faint) }
            }
            Text(SkyModel.format("yyyy년 M월 d일 H:mm", at), Modifier.padding(top = 14.dp).clickable(onClickLabel = "본 때 바꾸기") { onTime(at) { at = it } }.padding(vertical = 10.dp), style = Type.body, color = ink.star)
            Field("본 곳", location, { location = it })
            Text("하늘", Modifier.padding(top = 16.dp), style = Type.small, color = ink.faint)
            Row(Modifier.horizontalScroll(rememberScrollState())) { Choices((WEATHER + weather).distinct().map { it to it }, weather) { weather = it } }
            Text("얼마나 잘 보였나요", Modifier.padding(top = 10.dp), style = Type.small, color = ink.faint)
            Stars(rating) { rating = it }
            Field("적어 두기", notes, { notes = it }, lines = 4)
            JournalPhotoStore.resolve(context.filesDir, photo)?.let { Photo(it, Modifier.padding(top = 16.dp).fillMaxWidth().aspectRatio(1.5f), "붙인 사진") }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Act("사진 찍기") {
                    val file = JournalPhotoStore.newFile(context.filesDir); pending = file.name
                    try { camera.launch(JournalPhotoStore.captureUri(context, file)) } catch (e: android.content.ActivityNotFoundException) { pending = null; model.notice.value = "카메라 앱이 없어요" }
                }
                Act("앨범에서") { album.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (JournalPhotoStore.isStoredPhotoName(photo)) Act("사진 빼기") { attach(null) }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                Act("저장", main = true) { model.saveEntry(o, f?.korean ?: figure, at, location.trim(), notes.trim(), rating, weather, photo, siteOf(location.trim(), draft)); onClose() }
                Act("그만두기") { close() }
            }
        }
    }
}

@Composable
private fun FigurePicker(catalog: SkyCatalog, onClose: () -> Unit, onPick: (String) -> Unit) {
    val ink = LocalInk.current
    var query by rememberSaveable { mutableStateOf("") }
    val list = remember(query) { catalog.constellations.filter { query.isBlank() || it.korean.contains(query.trim()) }.sortedBy { it.korean } }
    LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(24.dp)) {
        item { Row(verticalAlignment = Alignment.CenterVertically) { Text("어떤 별자리를 봤나요", Modifier.weight(1f), style = Type.title, color = ink.star); Act("닫기", onClick = onClose) }; Field("이름으로 찾기", query, { query = it }) }
        items(list, key = { it.id }) { c ->
            Row(Modifier.fillMaxWidth().clickable { onPick(c.korean) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                FigureChart(catalog, c, lit = false, Modifier.size(56.dp)); Text(c.korean, Modifier.padding(start = 16.dp), style = Type.head, color = ink.star)
            }
        }
    }
}
