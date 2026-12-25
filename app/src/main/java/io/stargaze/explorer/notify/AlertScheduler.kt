package io.stargaze.explorer.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object AlertScheduler {

    private const val NIGHT_ALERT_WORK = "night_alert"
    private fun eventWorkName(key: String) = "event_alert_$key"

    /** Milliseconds from [nowMillis] until the next time the clock in [zone] shows [hour]:00. */
    fun millisUntilNextHour(nowMillis: Long, hour: Int, zone: TimeZone): Long {
        val next = Calendar.getInstance(zone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMillis) add(Calendar.DAY_OF_MONTH, 1)
        }
        return next.timeInMillis - nowMillis
    }

    /**
     * Queues the daily clear-sky check.
     * @param replace true when the hour changed and the existing schedule must be rebuilt;
     *   false to leave an already queued schedule alone (app start)
     */
    fun scheduleNightAlert(context: Context, hour: Int, replace: Boolean) {
        val delay = millisUntilNextHour(System.currentTimeMillis(), hour, TimeZone.getDefault())
        val request = PeriodicWorkRequestBuilder<NightAlertWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            NIGHT_ALERT_WORK,
            if (replace) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelNightAlert(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NIGHT_ALERT_WORK)
    }

    /**
     * Queues a one-time reminder for [atMillis].
     * @return false when that moment has already passed and nothing was queued
     */
    fun scheduleEventAlert(context: Context, key: String, title: String, message: String, atMillis: Long): Boolean {
        val delay = atMillis - System.currentTimeMillis()
        if (delay <= 0) return false
        val request = OneTimeWorkRequestBuilder<EventAlertWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    EventAlertWorker.KEY_EVENT to key,
                    EventAlertWorker.KEY_TITLE to title,
                    EventAlertWorker.KEY_MESSAGE to message,
                )
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(eventWorkName(key), ExistingWorkPolicy.REPLACE, request)
        return true
    }

    fun cancelEventAlert(context: Context, key: String) {
        WorkManager.getInstance(context).cancelUniqueWork(eventWorkName(key))
    }
}
