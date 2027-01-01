package io.stargaze.explorer.notify

import android.app.Application
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import io.stargaze.explorer.data.prefs.UserPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlertWorkTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val hour = 3_600_000L

    @Before fun start() = WorkManagerTestInitHelper.initializeTestWorkManager(app, Configuration.Builder().setExecutor(SynchronousExecutor()).build())

    private fun infos(name: String): List<WorkInfo> = WorkManager.getInstance(app).getWorkInfosForUniqueWork(name).get()

    /** With no saved place the check ends at once, whatever the hour and without the network. */
    @Test
    fun `a check that has run leaves the next one waiting for the chosen hour`() {
        runBlocking { assertTrue(UserPrefs(app).setAlertEnabled(true)); assertTrue(UserPrefs(app).setAlertHour(21)) }
        AlertScheduler.scheduleNightAlert(app, 21, replace = true)
        val first = infos(AlertScheduler.NIGHT_CHECK).single()
        WorkManagerTestInitHelper.getTestDriver(app)!!.run { setAllConstraintsMet(first.id); setInitialDelayMet(first.id) }
        val end = System.currentTimeMillis() + 10_000
        while (infos(AlertScheduler.NIGHT_CHECK).none { it.id != first.id && it.state == WorkInfo.State.ENQUEUED } && System.currentTimeMillis() < end) Thread.sleep(20)
        val next = infos(AlertScheduler.NIGHT_CHECK).single { it.id != first.id }
        assertEquals(WorkInfo.State.ENQUEUED, next.state)
        val wait = AlertScheduler.millisUntilNextHour(System.currentTimeMillis(), 21, java.util.TimeZone.getDefault())
        assertEquals(wait.toDouble(), next.initialDelayMillis.toDouble(), 120_000.0)
    }

    @Test
    fun `the drifting daily work of 1_3 is replaced`() {
        WorkManager.getInstance(app).enqueueUniquePeriodicWork(
            AlertScheduler.OLD_NIGHT_ALERT, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<NightAlertWorker>(24, TimeUnit.HOURS).setInitialDelay(5, TimeUnit.HOURS).build(),
        ).result.get()
        AlertScheduler.scheduleNightAlert(app, 21, replace = false)
        assertTrue(infos(AlertScheduler.OLD_NIGHT_ALERT).all { it.state == WorkInfo.State.CANCELLED })
        assertEquals(WorkInfo.State.ENQUEUED, infos(AlertScheduler.NIGHT_CHECK).single().state)
    }

    @Test
    fun `a shower reminder that comes after its night stays silent`() {
        runBlocking { assertTrue(UserPrefs(app).setEventSubscribed("geminids", true, setOf("geminids"))) }
        fun run(until: Long) = runBlocking {
            TestListenableWorkerBuilder<EventAlertWorker>(app, workDataOf(
                EventAlertWorker.KEY_EVENT to "geminids", EventAlertWorker.KEY_TITLE to "오늘 밤 쌍둥이자리 유성우", EventAlertWorker.KEY_MESSAGE to "글", EventAlertWorker.KEY_UNTIL to until,
            )).build().doWork()
        }
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java))
        run(System.currentTimeMillis() - hour); assertEquals(0, shown.size())
        run(System.currentTimeMillis() + hour); assertEquals(1, shown.size())
    }
}
