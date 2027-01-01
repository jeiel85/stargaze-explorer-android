package io.stargaze.explorer.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object AlertScheduler {

    internal const val NIGHT_CHECK = "night_check"
    /** The daily periodic work of 1.3. Every late run pushed the following ones later, until all of them came by day. */
    internal const val OLD_NIGHT_ALERT = "night_alert"
    internal fun eventWorkName(key: String) = "event_alert_$key"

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
     * Queues the next clear-sky check. Each check queues the one after it, so a late one does not delay the rest.
     * @param replace true when the hour changed and the existing schedule must be rebuilt;
     *   false to leave an already queued schedule alone (app start)
     */
    fun scheduleNightAlert(context: Context, hour: Int, replace: Boolean) {
        queueNight(context, hour, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP)
    }

    /** Called by a check that is about to end. */
    fun scheduleFollowingNight(context: Context, hour: Int) = queueNight(context, hour, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun queueNight(context: Context, hour: Int, policy: ExistingWorkPolicy) {
        // A minute of slack keeps a check that runs on the dot from queueing itself again for the same hour.
        val delay = millisUntilNextHour(System.currentTimeMillis() + SLACK, hour, TimeZone.getDefault()) + SLACK
        val request = OneTimeWorkRequestBuilder<NightAlertWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(OLD_NIGHT_ALERT)
        manager.enqueueUniqueWork(NIGHT_CHECK, policy, request)
    }

    fun cancelNightAlert(context: Context) {
        WorkManager.getInstance(context).run { cancelUniqueWork(OLD_NIGHT_ALERT); cancelUniqueWork(NIGHT_CHECK) }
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
                    EventAlertWorker.KEY_UNTIL to atMillis + EVENT_NIGHT,
                )
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(eventWorkName(key), ExistingWorkPolicy.REPLACE, request)
        return true
    }

    private const val SLACK = 60_000L
    /** From the evening reminder to the small hours: after this "tonight" would be wrong. */
    private const val EVENT_NIGHT = 8 * 3_600_000L

    fun cancelEventAlert(context: Context, key: String) {
        WorkManager.getInstance(context).cancelUniqueWork(eventWorkName(key))
    }
}
