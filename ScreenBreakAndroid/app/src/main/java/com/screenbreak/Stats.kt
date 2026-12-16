package com.screenbreak

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DayStats(
    val eyeTaken: Int = 0,
    val eyeSkipped: Int = 0,
    val mindfulTaken: Int = 0,
    val mindfulSkipped: Int = 0,
    val stretchTaken: Int = 0,
    val stretchSkipped: Int = 0,
    val stretchSeconds: Int = 0,
) {
    val taken: Int get() = eyeTaken + mindfulTaken + stretchTaken
}

/** Per-day counts of breaks taken and skipped, plus streak tracking, kept for the last 60 days. */
class StatsStore(context: Context) : StatsSink {
    private val sp = context.applicationContext.getSharedPreferences("stats", Context.MODE_PRIVATE)

    private fun dayKey(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

    val streak: Int get() = sp.getInt("streak", 0)
    val bestStreak: Int get() = sp.getInt("bestStreak", 0)

    override fun record(kind: Kind, outcome: Outcome, atMs: Long, seconds: Int) {
        val day = dayKey(atMs)
        val key = "$day.${storedName(kind)}.${outcome.name}"
        val e = sp.edit()
        e.putInt(key, sp.getInt(key, 0) + 1)
        if (kind == Kind.STRETCH && outcome == Outcome.TAKEN && seconds > 0) {
            val sk = "$day.WALK.SECONDS"
            e.putInt(sk, sp.getInt(sk, 0) + seconds)
        }
        if (outcome == Outcome.TAKEN) {
            // Clear missed/skipped breaks for today after a successful break.
            e.putInt("$day.EYE.SKIPPED", 0)
            e.putInt("$day.MINDFUL.SKIPPED", 0)
            e.putInt("$day.WALK.SKIPPED", 0)
            val nextStreak = streak + 1
            e.putInt("streak", nextStreak)
            e.putInt("bestStreak", maxOf(bestStreak, nextStreak))
        } else {
            e.putInt("streak", 0)
        }
        // Drop anything older than 60 days.
        val cutoff = dayKey(atMs - 60L * 86_400_000L)
        for (k in sp.all.keys) {
            if (k.contains('.') && k.substringBefore('.') < cutoff) e.remove(k)
        }
        e.apply()
    }

    /** The stretch break replaced the walk break and keeps its stored keys. */
    private fun storedName(kind: Kind) = if (kind == Kind.STRETCH) "WALK" else kind.name

    fun today(nowMs: Long = System.currentTimeMillis()): DayStats {
        val d = dayKey(nowMs)
        fun n(s: String) = sp.getInt("$d.$s", 0)
        return DayStats(
            n("EYE.TAKEN"), n("EYE.SKIPPED"), n("MINDFUL.TAKEN"), n("MINDFUL.SKIPPED"),
            n("WALK.TAKEN"), n("WALK.SKIPPED"), n("WALK.SECONDS"),
        )
    }

    fun clearAll() {
        sp.edit().clear().apply()
    }
}

/** "Skipped today: 1 eye. This one is a fresh chance.", or null when nothing was skipped. */
fun skippedSummary(s: DayStats): String? {
    val parts = buildList {
        if (s.eyeSkipped > 0) add("${s.eyeSkipped} eye")
        if (s.mindfulSkipped > 0) add("${s.mindfulSkipped} mindfulness")
        if (s.stretchSkipped > 0) add("${s.stretchSkipped} stretch")
    }
    return if (parts.isEmpty()) null else "Skipped today: " + parts.joinToString(", ") + ". This one is a fresh chance."
}

fun streakSummary(run: Int, best: Int): String? {
    if (run <= 0) return if (best > 0) "Start a new run with this one. Your best is $best." else null
    val core = if (run == 1) "1 break in a row" else "$run breaks in a row"
    return if (run >= best) "$core, your best yet" else "$core · best $best"
}
