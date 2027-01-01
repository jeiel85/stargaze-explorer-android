package io.stargaze.explorer.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.stargaze.explorer.BuildConfig
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.data.location.LocationProvider
import io.stargaze.explorer.data.model.City
import io.stargaze.explorer.data.model.PlaceCatalog
import io.stargaze.explorer.notify.StargazeNotifier
import io.stargaze.explorer.sky.Constellation
import io.stargaze.explorer.sky.Mark
import io.stargaze.explorer.sky.SkyPose
import io.stargaze.explorer.ui.pages.AtlasPage
import io.stargaze.explorer.ui.pages.Draft
import io.stargaze.explorer.ui.pages.DraftSaver
import io.stargaze.explorer.ui.pages.draftOf
import io.stargaze.explorer.ui.pages.EntryEditor
import io.stargaze.explorer.ui.pages.Gap
import io.stargaze.explorer.ui.pages.JournalPage
import io.stargaze.explorer.ui.pages.PlacesPage
import io.stargaze.explorer.ui.pages.TonightPage
import io.stargaze.explorer.ui.sky.STORY_LIFT
import io.stargaze.explorer.ui.sky.SkyScreen
import io.stargaze.explorer.ui.sky.SkyView
import io.stargaze.explorer.ui.sky.storyFov
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.TimeZone

private val TABS = listOf("하늘", "오늘 밤", "도감", "일기", "명소")

/** The whole app: one sky, and five ways of looking at it. */
@Composable
fun App(model: SkyModel) {
    val saved by model.settings.collectAsState(); val catalog by model.catalog.collectAsState(); val place by model.place.collectAsState()
    val settings = saved; val sky = catalog
    NightTheme(settings?.redLight == true) {
        val ink = LocalInk.current; val context = LocalContext.current; val c = model.controller
        Box(Modifier.fillMaxSize().background(ink.night)) {
            if (settings == null || sky == null) return@Box
            val pose = remember { SkyPose(context.applicationContext) }
            var ready by remember { mutableStateOf(false) }
            var tab by rememberSaveable { mutableIntStateOf(0) }
            var story by remember { mutableStateOf<Constellation?>(null) }
            var draft by rememberSaveable(stateSaver = DraftSaver) { mutableStateOf<Draft?>(null) }      // survives the camera app taking all the memory
            var choosingPlace by rememberSaveable { mutableStateOf(false) }
            var about by rememberSaveable { mutableStateOf(false) }
            var asking by remember { mutableStateOf<Pair<Long, (Long) -> Unit>?>(null) }
            val covered = draft != null || choosingPlace || about

            SkyView(sky, c, pose, place.site, SkyLight.entries[settings.skyLight].glow, settings.redLight, busy = tab == 0 && !covered) { ready = true }
            fun tell(f: Constellation?) {
                story = f; c.pinned = f?.index; c.picked = null
                if (f != null) { c.stopSeeking(); if (c.aiming) c.aim(false); c.lookAt(Mark.Figure(f.index), sky, storyFov(f), STORY_LIFT) }
            }
            fun write(figure: String) { draft = Draft(null, figure, model.entryTime(), place.name, place.site) }

            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Crossfade(tab, animationSpec = tween(350), label = "tab") { t ->
                        when (t) {
                            0 -> SkyScreen(model, sky, pose.available, { pose.needsCalibration }, story, ::tell, ::write, { choosingPlace = true }) { asking = (c.chosenTime ?: System.currentTimeMillis()) to { c.chosenTime = it } }
                            1 -> TonightPage(model, sky, onFind = { m, at ->
                                c.chosenTime = at; tab = 0
                                if (m is Mark.Figure) { tell(null); c.lookAt(m, sky, 60f) } else { tell(null); c.picked = m; c.lookAt(m, sky, 46f) }
                            }, onPlace = { choosingPlace = true }, onReminder = rememberReminder(model), onAbout = { about = true })
                            2 -> AtlasPage(model, sky) { tab = 0; tell(it) }
                            3 -> JournalPage(model, sky, onWrite = { write("") }, onEdit = { draft = draftOf(it) }, onSky = { log ->
                                val lat = log.latitude; val lng = log.longitude
                                if (lat != null && lng != null && log.location.isNotBlank()) model.visit(log.location, Site(lat, lng)) else model.comeBack()
                                c.chosenTime = log.timestamp; tab = 0; tell(null)
                                sky.named(log.constellationName)?.let { c.lookAt(Mark.Figure(it.index), sky, 62f) }
                            })
                            else -> PlacesPage(model) { p -> model.visit(p.name, Site(p.latitude, p.longitude)); tab = 0; tell(null); c.lookToward(180.0, 24.0, 76f) }
                        }
                    }
                }
                Tabs(tab) { if (it != tab) { if (it == 1) c.lookToward(215.0, 17.0, 72f); tab = it } else if (it == 0) tell(null) }
            }
            BackHandler(tab != 0 && !covered) { tab = 0 }

            if (choosingPlace) PlaceChooser(model) { choosingPlace = false }
            if (about) About { about = false }
            draft?.let { d -> EntryEditor(model, sky, d, onTime = { at, set -> asking = at to set }) { draft = null } }
            asking?.let { (at, set) -> MomentPicker(at, onDone = { set(it); asking = null }) { asking = null } }
            Notice(model)
            AnimatedVisibility(!ready, exit = fadeOut(tween(900))) { Box(Modifier.fillMaxSize().background(ink.night)) }
        }
    }
}

@Composable
private fun Tabs(chosen: Int, onPick: (Int) -> Unit) {
    val ink = LocalInk.current
    Row(Modifier.fillMaxWidth().background(ink.night.copy(alpha = if (chosen == 0) 0.86f else 0.94f)).height(56.dp), horizontalArrangement = Arrangement.Center) {
        for ((i, name) in TABS.withIndex()) Box(
            Modifier.weight(1f, fill = true).widthIn(max = 120.dp).fillMaxSize().clickable(role = Role.Tab) { onPick(i) }.semantics { selected = i == chosen }
                .drawBehind { if (i == chosen) drawCircle(ink.gold, 2.4.dp.toPx(), Offset(size.width / 2, 7.dp.toPx())) },
            contentAlignment = Alignment.Center,
        ) { Text(name, style = Type.action, color = if (i == chosen) ink.gold else ink.quiet) }
    }
}

/** Runs the given step once notifications may be shown, asking for the permission when needed. */
@Composable
private fun rememberReminder(model: SkyModel): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun openSettings() {
        model.notice.value = "기기 설정에서 이 앱의 알림을 켜 주세요."
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // The permission can be there while notifications are switched off in the device's settings.
        if (ok) { if (StargazeNotifier.canPost(context)) waiting?.invoke() else openSettings() } else model.notice.value = "알림이 꺼져 있어요. 기기 설정에서 켤 수 있어요."
        waiting = null
    }
    return { step ->
        if (StargazeNotifier.canPost(context)) step()
        else if (Build.VERSION.SDK_INT >= 33) { waiting = step; ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        else openSettings()
    }
}

@Composable
private fun Notice(model: SkyModel) {
    val ink = LocalInk.current
    val words by model.notice.collectAsState()
    LaunchedEffect(words) { if (words != null) { delay(4_200); model.notice.value = null } }
    var last by remember { mutableStateOf("") }; words?.let { last = it }
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 70.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(words != null, enter = fadeIn(), exit = fadeOut()) {
            Text(last, Modifier.background(ink.night.copy(alpha = 0.92f)).padding(horizontal = 20.dp, vertical = 14.dp), style = Type.body, color = ink.star, textAlign = TextAlign.Center)
        }
    }
}

/** Whose sky to show: the device's own place, a city, or one of the dark places. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceChooser(model: SkyModel, onClose: () -> Unit) {
    val ink = LocalInk.current; val context = LocalContext.current
    val here by model.place.collectAsState(); val locating by model.locating.collectAsState()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { model.locate(); onClose() } else model.notice.value = "위치 권한 없이도 아래에서 고른 곳의 하늘을 볼 수 있어요."
    }
    Sheet("어디의 하늘을 볼까요", onClose) {
        Text("별의 자리는 수십 km쯤 움직여도 거의 그대로예요. 그래서 대략적인 위치만 써요.", style = Type.body, color = ink.quiet)
        Act(if (locating) "찾고 있어요" else "내 위치로 맞추기", main = true, enabled = !locating) {
            if (LocationProvider.hasLocationPermission(context)) { model.locate(); onClose() } else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        Gap(); Head("도시")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) { for (city in City.ALL) Act(city.name, main = !here.followsDevice && here.name == city.name) { model.setPlace(city.name, Site(city.latitude, city.longitude)); onClose() } }
        Gap(); Head("별 보러 가는 곳")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) { for (p in PlaceCatalog.ALL) Act(p.name, main = here.name == p.name) { model.setPlace(p.name, Site(p.latitude, p.longitude)); onClose() } }
    }
}

@Composable
private fun About(onClose: () -> Unit) {
    val ink = LocalInk.current; val context = LocalContext.current
    var license by remember { mutableStateOf<String?>(null) }
    fun web(url: String) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    val text = license
    if (text != null) return Sheet("글꼴 라이선스", { license = null }) { Text(remember(text) { context.assets.open("licenses/$text").bufferedReader().use { it.readText() } }, style = Type.small, color = ink.quiet) }
    Sheet("별자리 탐험 ${BuildConfig.VERSION_NAME}", onClose) {
        Head("별과 행성")
        Text("별의 자리와 밝기는 위키데이터(CC0)에서 가져왔어요. 해와 달, 행성의 자리는 기기 안에서 계산해요. 은하수와 달 그림, 별자리 선은 직접 그렸어요.", style = Type.body, color = ink.quiet)
        Gap(); Head("구름과 유성우")
        Text("구름과 기온은 Open-Meteo.com 예보(CC BY 4.0)예요. 유성우 날짜는 국제유성기구 달력의 값으로 계산해요.", style = Type.body, color = ink.quiet)
        Act("Open-Meteo 열기") { web("https://open-meteo.com/") }
        Gap(); Head("개인정보")
        Text("일기, 사진, 후기, 설정은 이 기기에만 저장돼요. 구름 예보를 받을 때 보고 있는 곳의 좌표를 1 km쯤으로 어림해 Open-Meteo에 보내고, 위치 이름은 기기의 주소 찾기 기능으로 알아내요. 위치는 앱을 쓰는 동안에만, 허락했을 때만 읽어요.", style = Type.body, color = ink.quiet)
        Act("개인정보처리방침") { web("https://jeiel85.github.io/stargaze-explorer-android/privacy.html") }
        Gap(); Head("글꼴")
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) { Act("함렛") { license = "OFL-Hahmlet.txt" }; Act("프리텐다드") { license = "OFL-Pretendard.txt" } }
    }
}

@Composable
private fun Sheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    val ink = LocalInk.current
    BackHandler(onBack = onClose)
    Box(Modifier.fillMaxSize().background(ink.night.copy(alpha = 0.93f)).clickable(enabled = false) {}, contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, Modifier.weight(1f), style = Type.title, color = ink.star); Act("닫기", onClick = onClose) }
            content()
        }
    }
}

/** A date, then a time of day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MomentPicker(at: Long, onDone: (Long) -> Unit, onClose: () -> Unit) {
    val zone = TimeZone.getDefault()
    // The date picker speaks UTC midnights, so local dates are shifted by the zone offset.
    val low = LocalConfiguration.current.screenHeightDp < 560      // a phone on its side has no room for a calendar or a clock face
    val date = rememberDatePickerState(initialSelectedDateMillis = at + zone.getOffset(at), initialDisplayMode = if (low) DisplayMode.Input else DisplayMode.Picker)
    val start = remember { Calendar.getInstance(zone).apply { timeInMillis = at } }
    val time = rememberTimePickerState(start.get(Calendar.HOUR_OF_DAY), start.get(Calendar.MINUTE), is24Hour = true)
    var second by remember { mutableStateOf(false) }
    DatePickerDialog(onClose, confirmButton = {
        Act(if (second) "이때로" else "다음", main = true) {
            if (!second) second = true else {
                val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = date.selectedDateMillis ?: (at + zone.getOffset(at)) }
                onDone(Calendar.getInstance(zone).apply { clear(); set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), time.hour, time.minute) }.timeInMillis)
            }
        }
    }, dismissButton = { Act(if (second) "날짜로" else "그만두기") { if (second) second = false else onClose() } }) {
        if (!second) DatePicker(date, title = null, showModeToggle = !low) else Box(Modifier.fillMaxWidth().padding(top = 28.dp), contentAlignment = Alignment.Center) { if (low) TimeInput(time) else TimePicker(time) }
    }
}
