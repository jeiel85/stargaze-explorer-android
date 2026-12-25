package io.stargaze.explorer.notify

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.stargaze.explorer.MainActivity

object StargazeNotifier {

    private const val TAG = "StargazeNotifier"
    private const val CHANNEL_ID = "stargazing_alerts_channel_id"

    /** False when the permission is missing or the user turned the app's notifications off. */
    fun canPost(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * Shows a notification.
     * @return false when it was not shown, so callers never report a notification that did not appear
     */
    @SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, title: String, message: String): Boolean {
        if (!canPost(context)) return false
        val manager = NotificationManagerCompat.from(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "별자리 관측 알림", NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "맑은 밤 알림과 유성우 극대 알림"
            }
            manager.createNotificationChannel(channel)
        }

        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.star_big_on)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()

        return try {
            manager.notify(id, notification)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Notification permission was revoked", e)
            false
        }
    }

    const val ID_NIGHT_ALERT = 1001
    const val ID_CONDITIONS_NOW = 1002
    fun eventNotificationId(key: String): Int = 2000 + (key.hashCode() and 0x7FFF)
}
