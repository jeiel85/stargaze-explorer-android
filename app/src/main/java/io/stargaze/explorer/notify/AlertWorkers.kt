package io.stargaze.explorer.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.stargaze.explorer.data.prefs.UserPrefs
import io.stargaze.explorer.data.prefs.UserSettings
import io.stargaze.explorer.data.remote.Forecast
import io.stargaze.explorer.data.remote.StargazingAdvisor
import io.stargaze.explorer.data.remote.WeatherApiClient
import java.util.Calendar

/**
 * Runs once a day around the hour the user picked. Fetches the cloud forecast for the place the
 * app is set to and notifies only when the next hours are clear enough.
 */
class NightAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val settings = UserPrefs(applicationContext).current()
        if (!settings.alertEnabled) return Result.success()
        val result = check(settings)
        if (result != Result.retry() && !isStopped) AlertScheduler.scheduleFollowingNight(applicationContext, settings.alertHour)
        return result
    }

    private suspend fun check(settings: UserSettings): Result {
        val lat = settings.lastLatitude ?: return Result.success()
        val lng = settings.lastLongitude ?: return Result.success()

        // WorkManager may run this hours late (Doze, no network). A "tonight" reminder in the
        // morning would be wrong, so skip that day instead.
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (!StargazingAdvisor.isNightReminderHour(hour)) return Result.success()

        val forecast = WeatherApiClient.fetch(lat, lng)
            ?: return if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()

        // The next three hours matter, not the minute the work happened to run.
        val now = System.currentTimeMillis()
        val message = StargazingAdvisor.goodNightMessage(
            settings.lastLocationName ?: "저장된 위치", forecast.meanCloud(now, now + 3 * Forecast.HOUR), forecast.at(now)?.temperature
        ) ?: return Result.success()

        StargazeNotifier.post(applicationContext, StargazeNotifier.ID_NIGHT_ALERT, message.first, message.second)
        return Result.success()
    }

    private companion object {
        const val MAX_RETRIES = 2
    }
}

/** One-time reminder on the evening before a meteor shower peak the user subscribed to. */
class EventAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val key = inputData.getString(KEY_EVENT) ?: return Result.success()
        val title = inputData.getString(KEY_TITLE) ?: return Result.success()
        val message = inputData.getString(KEY_MESSAGE) ?: return Result.success()
        // The device may have been off or asleep for hours or days since the evening this was meant for.
        if (System.currentTimeMillis() > inputData.getLong(KEY_UNTIL, Long.MAX_VALUE)) return Result.success()
        // The user may have unsubscribed after this work was queued and before it was cancelled.
        if (key !in UserPrefs(applicationContext).current().subscribedEvents) return Result.success()
        StargazeNotifier.post(applicationContext, StargazeNotifier.eventNotificationId(key), title, message)
        return Result.success()
    }

    companion object {
        const val KEY_EVENT = "event_key"
        const val KEY_TITLE = "title"
        const val KEY_MESSAGE = "message"
        const val KEY_UNTIL = "until"
    }
}
