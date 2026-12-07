package com.screenbreak

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restarts the timers after the phone boots, if enabled. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (Prefs.bool(context, "startOnBoot")) BreakService.start(context)
        WindDownScheduler.schedule(context)
    }
}

/** Fires the bedtime wind-down reminder, then books the next night's. */
class WindDownReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs.bool(context, "windDown")) {
            Notifier.createChannels(context)
            Notifier.windDown(context, Prefs.int(context, "windDownLead"))
        }
        WindDownScheduler.schedule(context)
    }
}

object WindDownScheduler {
    private fun pendingIntent(c: Context) = PendingIntent.getBroadcast(
        c, 42, Intent(c, WindDownReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Books (or cancels) the next reminder. Inexact on purpose: a nudge does not need an exact-alarm permission. */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = pendingIntent(c)
        if (!Prefs.bool(c, "windDown")) {
            am.cancel(pi)
            return
        }
        val at = WindDown.nextTriggerMs(
            System.currentTimeMillis(), Prefs.int(c, "bedtimeMinutes"), Prefs.int(c, "windDownLead"))
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }
}
