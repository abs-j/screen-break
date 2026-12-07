package com.screenbreak

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the timers running. It counts only while the screen is on: the ticker stops on screen-off
 * and restarts on screen-on, so it costs nothing while the phone is idle.
 */
class BreakService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastTick = SystemClock.elapsedRealtime()
    private var registered = false

    private val ticker = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            val dt = ((now - lastTick) / 1000.0).coerceIn(0.0, 5.0)
            lastTick = now
            Core.tick(System.currentTimeMillis(), dt)
            handler.postDelayed(this, 1000)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    handler.removeCallbacks(ticker)
                    Core.screenOff(System.currentTimeMillis())
                }
                Intent.ACTION_SCREEN_ON -> {
                    Core.screenOn(System.currentTimeMillis())
                    startTicker()
                }
            }
        }
    }

    private fun startTicker() {
        handler.removeCallbacks(ticker)
        lastTick = SystemClock.elapsedRealtime()
        handler.post(ticker)
    }

    override fun onCreate() {
        super.onCreate()
        Core.init(this)
        Notifier.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this, Notifier.ID_STATUS, Notifier.status(this, Core.statusText()),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (!registered) {
            ContextCompat.registerReceiver(
                this, screenReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED)
            registered = true
        }
        Core.setRunning(true)
        if (getSystemService(PowerManager::class.java).isInteractive) {
            Core.screenOn(System.currentTimeMillis())
            startTicker()
        } else {
            Core.screenOff(System.currentTimeMillis())
        }
        WindDownScheduler.schedule(this)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        if (registered) unregisterReceiver(screenReceiver)
        registered = false
        Core.shutdown()
        Core.setRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(c: Context) = ContextCompat.startForegroundService(c, Intent(c, BreakService::class.java))
    }
}
