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
import io.stargaze.explorer.ui.sky.SkyLabels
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

    private fun shot(name: String, bg: String, scroll: Int = 0, content: @Composable () -> Unit) {
        val b = BitmapFactory.decodeFile("$out/$bg.png").asImageBitmap()
        rule.setContent { NightTheme(name.endsWith("red")) { Box(Modifier.fillMaxSize()) { Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); content() } } }
        rule.mainClock.advanceTimeBy(1500)
        repeat(scroll) { i -> rule.onRoot().captureRoboImage("$out/s_$name$i.png"); rule.onRoot().performTouchInput { swipeUp(bottom * 0.85f, bottom * 0.15f, 600) }; rule.mainClock.advanceTimeBy(1500) }
        rule.onRoot().captureRoboImage("$out/s_$name$scroll.png")
    }

    @Test fun tonight() { val m = model(); shot("tonight", "bg1", 3) { TonightPage(m, m.catalog.value!!, { _, _ -> }, {}, {}, {}) } }
    @Test fun atlas() { val m = model(); m.saveEntry(null, "오리온자리", 1799500000000L, "강릉 안반데기", "삼태성이 또렷했다. 대성운도 뿌옇게 보였다.", 4f, "맑음", null, Site(37.6, 128.7)); Thread.sleep(500); shot("atlas", "bg1") { AtlasPage(m, m.catalog.value!!) {} } }
    @Test fun journal() { val m = model(); m.saveEntry(null, "오리온자리", 1799500000000L, "강릉 안반데기", "삼태성이 또렷했다. 대성운도 뿌옇게 보였다.", 4f, "맑음", null, Site(37.6, 128.7)); Thread.sleep(500); shot("journal", "bg1") { JournalPage(m, m.catalog.value!!, {}, {}, {}) } }
    @Test fun editor() { val m = model(); shot("editor", "bg1") { EntryEditor(m, m.catalog.value!!, Draft(null, "오리온자리", 1799500000000L, "서울", null), { _, _ -> }) {} } }
    @Test fun places() { val m = model(); shot("places", "bg1") { PlacesPage(m) {} } }
    @Test fun sky() {
        val m = model(); val c = m.controller; c.chosenTime = ORION
        c.lookToward(178.0, 39.0, 92f)
        repeat(400) { c.step(0.016, ORION, Site(37.57, 126.98), null, 411.0 / 892, m.catalog.value!!, 0.12f, false) }
        shot("sky", "bg2") { SkyLabels(c, m.catalog.value!!); SkyScreen(m, m.catalog.value!!, true, { false }, null, {}, {}, {}, {}) }
    }
    @Test fun story() {
        val m = model(); val c = m.controller; c.chosenTime = ORION; val ori = m.catalog.value!!["Ori"]!!
        c.lookToward(178.0, 39.0, 92f); repeat(400) { c.step(0.016, ORION, Site(37.57, 126.98), null, 411.0 / 892, m.catalog.value!!, 0.12f, false) }
        shot("story", "bg2") { SkyLabels(c, m.catalog.value!!); SkyScreen(m, m.catalog.value!!, true, { false }, ori, {}, {}, {}, {}) }
    }

    private companion object { const val ORION = 1_799_588_400_000L }     // 2027-01-10 22:40 in Korea
}
