package com.screenbreak

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notifier {
    const val CH_STATUS = "status"
    const val CH_BREAKS = "breaks"
    const val ID_STATUS = 1
    const val ID_WIND = 4
    fun createChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, "Timer status", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Quiet notification that keeps the timers running"
                setShowBadge(false)
            })
        nm.createNotificationChannel(
            NotificationChannel(CH_BREAKS, "Bedtime reminder", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "The optional wind-down reminder before bed"
            })
    }

    private fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun status(c: Context, text: String): Notification =
        NotificationCompat.Builder(c, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_eye)
            .setContentTitle("ScreenBreak")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(openApp(c))
            .build()

    fun updateStatus(c: Context, text: String) = notify(c, ID_STATUS, status(c, text))

    private fun reminder(c: Context, title: String, text: String) =
        NotificationCompat.Builder(c, CH_BREAKS)
            .setSmallIcon(R.drawable.ic_stat_eye)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(openApp(c))

    fun windDown(c: Context, leadMinutes: Int) {
        val text = "Bedtime is in about $leadMinutes minutes. A good time to dim your screens and start winding down."
        notify(c, ID_WIND, reminder(c, "Time to wind down", text).build())
    }

    /** Opens the system page for the quiet status notification, where it can be switched off. */
    fun openStatusChannelSettings(c: Context) {
        val i = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CH_STATUS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(i)
    }

    /** True once the status notification channel has been switched off, so the service runs without a visible notification. */
    fun statusHidden(c: Context): Boolean {
        val ch = c.getSystemService(NotificationManager::class.java).getNotificationChannel(CH_STATUS)
        return ch != null && ch.importance == NotificationManager.IMPORTANCE_NONE
    }

    fun cancel(c: Context, id: Int) = NotificationManagerCompat.from(c).cancel(id)

    fun canNotify(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(c).areNotificationsEnabled()

    private fun notify(c: Context, id: Int, n: Notification) {
        if (!canNotify(c)) return
        NotificationManagerCompat.from(c).notify(id, n)
    }
}
