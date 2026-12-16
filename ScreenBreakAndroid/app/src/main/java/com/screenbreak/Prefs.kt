package com.screenbreak

import android.content.Context
import java.time.Instant
import java.time.ZoneId

/** User settings in SharedPreferences. Defaults match the Mac app. */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("screenbreak", Context.MODE_PRIVATE)

    private val intDefaults = mapOf(
        "breakEveryMinutes" to 20,
        "eyeSeconds" to 30,
        "mindfulSeconds" to 60,
        "stretchSeconds" to 120,
        "sessionResetMinutes" to 15,
        "bedtimeMinutes" to 22 * 60 + 30,
        "windDownLead" to 60,
        "smartIdleSeconds" to 120,
        "snoozeMinutes" to 5,
        "preBreakPillSeconds" to 30,
        "holdToSkipSeconds" to 3,
        "chimeVolume" to 35,
    )
    private val stringDefaults = mapOf(
        "countMode" to "smart",   // "smart" = touch or video, "screen" = screen-on time
    )
    private val boolDefaults = mapOf(
        "windDown" to false,
        "startOnBoot" to true,
        "chimeEnabled" to true,
        "autoResumeAfterBreak" to false,
    )

    fun ensureDefaults(c: Context) {
        val prefs = sp(c)
        if (!prefs.getBoolean("v2Applied", false)) {
            val e = prefs.edit()
            if (prefs.contains("eyeSeconds") && prefs.getInt("eyeSeconds", 30) == 20) {
                e.putInt("eyeSeconds", 30)
            }
            e.putBoolean("v2Applied", true).apply()
        }
        if (!prefs.getBoolean("v211Applied", false)) {
            val e = prefs.edit()
            if (!prefs.contains("preBreakPillSeconds")) {
                e.putInt("preBreakPillSeconds", 30)
            }
            e.putBoolean("v211Applied", true).apply()
        }
    }

    fun int(c: Context, key: String): Int = sp(c).getInt(key, intDefaults.getValue(key))
    fun bool(c: Context, key: String): Boolean = sp(c).getBoolean(key, boolDefaults.getValue(key))
    fun str(c: Context, key: String): String = sp(c).getString(key, stringDefaults.getValue(key)) ?: stringDefaults.getValue(key)
    fun setStr(c: Context, key: String, v: String) = sp(c).edit().putString(key, v).apply()
    fun setInt(c: Context, key: String, v: Int) = sp(c).edit().putInt(key, v).apply()
    fun setBool(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()

    fun resetToDefaults(c: Context) {
        val e = sp(c).edit()
        for ((k, v) in intDefaults) e.putInt(k, v)
        for ((k, v) in boolDefaults) e.putBoolean(k, v)
        for ((k, v) in stringDefaults) e.putString(k, v)
        e.apply()
    }

    fun seconds(c: Context, kind: Kind): Int = engineConfig(c).duration(kind)

    /** Counts up each time, so each kind of break rotates through its tips. */
    fun nextTipIndex(c: Context, kind: Kind): Int {
        val key = "tipIndex.${kind.name}"
        val i = sp(c).getInt(key, 0)
        setInt(c, key, i + 1)
        return i
    }

    fun engineConfig(c: Context) = EngineConfig(
        intervalSec = int(c, "breakEveryMinutes") * 60,
        eyeSec = int(c, "eyeSeconds"),
        mindfulSec = int(c, "mindfulSeconds"),
        stretchSec = int(c, "stretchSeconds"),
        sessionResetSec = int(c, "sessionResetMinutes") * 60,
        snoozeSec = int(c, "snoozeMinutes") * 60,
        preBreakPillSec = int(c, "preBreakPillSeconds"),
        idleSec = int(c, "smartIdleSeconds"),
    )
}

/** Suggestions and encouragement shown on breaks, the same as the Mac app. Pure so they can be tested. */
object Tips {
    val eyes = listOf(
        "Pick the farthest thing you can see and let your eyes rest on it.",
        "Soften your gaze and take in the whole view.",
        "Blink slowly and fully, about 10 times.",
        "Look out of a window and notice something new.",
    )
    val mindful = listOf(
        "Breathe in for 4, hold for 4, out for 6.",
        "Notice 5 things you can see and 3 things you can hear.",
        "Unclench your jaw, drop your shoulders and breathe.",
        "Think of one thing that went well today.",
        "Close your eyes and follow 5 slow breaths.",
    )
    val stretches = listOf(
        "Roll your shoulders back 10 times.",
        "Neck stretch: ear toward shoulder, 20 seconds each side.",
        "Reach overhead, then lean gently to each side.",
        "Hip flexor stretch, 30 seconds each side.",
        "Chest opener: clasp your hands behind your back and lift.",
        "Wrist and forearm stretch, 20 seconds each side.",
        "Do 10 slow bodyweight squats.",
        "Walk to a window and look outside.",
        "Calf raises, 15 reps.",
    )
    val cheers = listOf(
        "You showed up for yourself. That counts.",
        "Small breaks, big difference. You're doing great.",
        "Your future self says thank you.",
        "Great focus. Now enjoy the reward.",
        "One kind choice at a time. Keep going!",
    )

    fun pick(list: List<String>, index: Int): String = list[Math.floorMod(index, list.size)]

    fun list(kind: Kind) = when (kind) {
        Kind.EYE -> eyes
        Kind.MINDFUL -> mindful
        Kind.STRETCH -> stretches
    }

    fun headline(kind: Kind) = when (kind) {
        Kind.EYE -> "30 seconds for your eyes"
        Kind.MINDFUL -> "A minute for your mind"
        Kind.STRETCH -> "Two minutes to move and drink water"
    }

    /** Shown once the countdown reaches zero. */
    fun finished(kind: Kind) = when (kind) {
        Kind.EYE -> "Eyes refreshed. Tap anywhere to carry on."
        Kind.MINDFUL -> "Nicely done. Tap anywhere when you're ready."
        Kind.STRETCH -> "Great work. Tap anywhere when you're back."
    }

    fun progress(taken: Int) = when (taken) {
        0 -> "Your first break of the day. Great way to start!"
        1 -> "1 break done today. You're on your way!"
        else -> "$taken breaks done today. Keep it going!"
    }
}

/** Bedtime wind-down reminder timing. */
object WindDown {
    fun targetMinutes(bedtimeMinutes: Int, leadMinutes: Int): Int =
        (((bedtimeMinutes - leadMinutes) % 1440) + 1440) % 1440

    /** The next time the reminder should fire, strictly after [nowMs]. */
    fun nextTriggerMs(nowMs: Long, bedtimeMinutes: Int, leadMinutes: Int, zone: ZoneId = ZoneId.systemDefault()): Long {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val t = targetMinutes(bedtimeMinutes, leadMinutes)
        var next = now.toLocalDate().atTime(t / 60, t % 60).atZone(zone)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next.toInstant().toEpochMilli()
    }
}
