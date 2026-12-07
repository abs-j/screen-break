package com.screenbreak

import android.content.Context
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/**
 * Notices that you are touching the screen, without seeing what you touch. It adds a one-pixel invisible window;
 * Android tells that window whenever a touch lands outside it, and passes no position or content.
 * Needs the "display over other apps" permission.
 */
class TouchSensor(private val app: Context, private val onTouch: () -> Unit) {
    private val wm = app.getSystemService(WindowManager::class.java)
    private var view: View? = null
    val active: Boolean get() = view != null

    fun start() {
        if (view != null) return
        val v = object : View(app) {
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) onTouch()
                return false
            }
        }
        val lp = WindowManager.LayoutParams(
            1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START }
        runCatching { wm.addView(v, lp); view = v }
    }

    fun stop() {
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }
}

/**
 * Notices phone calls, and other apps using the microphone or camera, without any permission.
 * Android only reports that they are in use; nothing is heard or seen.
 */
class CallSensor(private val app: Context) {
    private val camerasInUse = mutableSetOf<String>()

    init {
        runCatching {
            app.getSystemService(CameraManager::class.java).registerAvailabilityCallback(
                object : CameraManager.AvailabilityCallback() {
                    override fun onCameraUnavailable(id: String) { camerasInUse += id }
                    override fun onCameraAvailable(id: String) { camerasInUse -= id }
                }, Handler(Looper.getMainLooper()))
        }
    }

    fun inCall(): Boolean {
        val am = app.getSystemService(AudioManager::class.java) ?: return false
        val calling = am.mode == AudioManager.MODE_RINGTONE || am.mode == AudioManager.MODE_IN_CALL ||
            am.mode == AudioManager.MODE_IN_COMMUNICATION
        // The "hey assistant" listener records in the background all day, so it does not count.
        val recording = runCatching {
            am.activeRecordingConfigurations.any { it.clientAudioSource !in BACKGROUND_SOURCES }
        }.getOrDefault(false)
        return calling || recording || camerasInUse.isNotEmpty()
    }

    private companion object {
        const val HOTWORD = 1999
        val BACKGROUND_SOURCES = setOf(HOTWORD, MediaRecorder.AudioSource.VOICE_RECOGNITION)
    }
}

object Media {
    /**
     * True while something that looks like video is playing. It reads the audio that apps are playing, so it sees
     * video with sound. It ignores music and speech such as podcasts, and cannot see muted video.
     */
    fun videoPlaying(c: Context): Boolean {
        val am = c.getSystemService(AudioManager::class.java) ?: return false
        return runCatching {
            am.activePlaybackConfigurations.any { cfg ->
                val a = cfg.audioAttributes
                (a.usage == AudioAttributes.USAGE_MEDIA || a.usage == AudioAttributes.USAGE_GAME) &&
                    a.contentType != AudioAttributes.CONTENT_TYPE_MUSIC &&
                    a.contentType != AudioAttributes.CONTENT_TYPE_SPEECH
            }
        }.getOrDefault(false)
    }
}
