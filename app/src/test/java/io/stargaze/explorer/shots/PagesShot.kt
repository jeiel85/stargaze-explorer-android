package io.stargaze.explorer.shots

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.data.remote.Forecast
import io.stargaze.explorer.data.remote.SkyHour
import io.stargaze.explorer.ui.NightTheme
import io.stargaze.explorer.ui.SkyModel
import io.stargaze.explorer.ui.Weather
import io.stargaze.explorer.ui.pages.AtlasPage
import io.stargaze.explorer.ui.pages.Draft
import io.stargaze.explorer.ui.pages.EntryEditor
import io.stargaze.explorer.ui.pages.JournalPage
import io.stargaze.explorer.ui.pages.PlacesPage
import io.stargaze.explorer.ui.pages.TonightPage
import io.stargaze.explorer.ui.sky.SkyScreen
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sin

/** Draws the pages over a sky painted by the app's own shaders. Runs only from tools/sky/shots.sh. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h892dp-420dpi")
class PagesShot {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val out = System.getenv("SHOTS").orEmpty()

    @Before fun onlyOnRequest() = assumeTrue(out.isNotEmpty())

    private fun model(): SkyModel {
        val m = SkyModel(app)
        val end = System.currentTimeMillis() + 20_000
        while ((m.catalog.value == null || m.settings.value == null || m.tonight.value == null || m.places.value.isEmpty()) && System.currentTimeMillis() < end) { Thread.sleep(50); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        val now = System.currentTimeMillis() / 3_600_000 * 3_600_000
        fun fake(k: Int) = Forecast((-18..54).map { SkyHour(now + it * Forecast.HOUR, (45 + 45 * sin(it / 3.4 + k)).coerceIn(0.0, 100.0) * (0.4 + 0.15 * k).coerceAtMost(1.0), -3.0 - it / 9.0) }, System.currentTimeMillis())
        m.weather.value = Weather.Known(fake(0)); m.placeWeather.value = m.places.value.associate { it.id to fake(it.id) }
        return m
    }

    private fun nights(m: SkyModel) {
        m.saveEntry(null, "거문고자리", 1786540200000L, "영양 반딧불이천문대", "베가가 머리 바로 위에 있었다. 유성 세 개.", 5f, "맑음", null, Site(36.8, 129.2))
        m.saveEntry(null, "카시오페이아자리", 1794051600000L, "양평 벗고개터널", "달이 밝아서 W만 겨우 이었다.", 3f, "구름 조금", null, Site(37.5, 127.4))
        m.saveEntry(null, "오리온자리", 1799500000000L, "강릉 안반데기", "삼태성이 또렷했다. 대성운도 뿌옇게 보였다.", 4f, "맑음", null, Site(37.6, 128.7))
        Thread.sleep(500)
    }

    private fun shot(name: String, bg: String, scroll: Int = 0, content: @Composable () -> Unit) {
        val b = BitmapFactory.decodeFile("$out/$bg.png").asImageBitmap()
        rule.setContent { NightTheme(name.endsWith("red")) { Box(Modifier.fillMaxSize()) { Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); content() } } }
        rule.mainClock.advanceTimeBy(1500)
        repeat(scroll) { i -> rule.onRoot().captureRoboImage("$out/s_$name$i.png"); rule.onRoot().performTouchInput { swipeUp(bottom * 0.85f, bottom * 0.15f, 600) }; rule.mainClock.advanceTimeBy(1500) }
        rule.onRoot().captureRoboImage("$out/s_$name$scroll.png")
    }

    @Test fun tonight() { val m = model(); shot("tonight", "bg1", 3) { TonightPage(m, m.catalog.value!!, { _, _ -> }, {}, {}, {}) } }
    @Test fun atlas() { val m = model(); nights(m); shot("atlas", "bg1") { AtlasPage(m, m.catalog.value!!) {} } }
    @Test fun journal() { val m = model(); nights(m); shot("journal", "bg1") { JournalPage(m, m.catalog.value!!, {}, {}, {}) } }
    @Test fun editor() { val m = model(); shot("editor", "bg1") { EntryEditor(m, m.catalog.value!!, Draft(null, "오리온자리", 1799500000000L, "서울", null), { _, _ -> }) {} } }
    @Test fun places() { val m = model(); shot("places", "bg1") { PlacesPage(m) {} } }
    @Test fun summer() = overhead("summer", SUMMER, 190.0, 21.0, 84f, "bg4", "Sgr")
    @Test fun dusk() = overhead("dusk", DUSK, 290.0, 24.0, 84f, "bg5", "Cyg")
    @Test fun red() = overhead("summer_red", SUMMER, 190.0, 21.0, 84f, "bg6", "Sgr")
    @Test fun sky() = overhead("sky", ORION, 176.0, 46.0, 92f, "bg2", "Ori")
    @Test fun story() = overhead("story", ORION, 176.0, 43.5, 70.4f, "bg3", "Ori", open = true)

    /** The same view tools/sky/shots.sh painted the background with. */
    private fun overhead(name: String, time: Long, azimuth: Double, altitude: Double, fov: Float, bg: String, focus: String, open: Boolean = false) {
        val m = model(); val c = m.controller; val sky = m.catalog.value!!; c.chosenTime = time
        c.lookToward(azimuth, altitude, fov)
        repeat(400) { c.step(0.016, time, Site(37.57, 126.98), null, 411.0 / 892, sky, 0.12f, false) }
        check(sky.constellations[c.focus].id == focus) { "$name: ${sky.constellations[c.focus].id}" }
        shot(name, bg) { SkyScreen(m, sky, true, { false }, if (open) sky[focus] else null, {}, {}, {}, {}) }
    }

    /** Hours in Korea. */
    private companion object {
        const val ORION = 1_799_588_400_000L      // 2027-01-10 22:40
        const val SUMMER = 1_817_559_000_000L     // 2027-08-06 22:30
        const val DUSK = 1_799_141_160_000L       // 2027-01-05 18:26
    }
}
