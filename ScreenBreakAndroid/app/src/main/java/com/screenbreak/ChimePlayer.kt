package com.screenbreak

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Synthesizes soft harmonic start and completion chimes in memory with zero external files. */
class ChimePlayer {
    private var track: AudioTrack? = null

    fun playStartChime(volumePercent: Int) {
        val pcm = buildChimePCM(
            notes = listOf(Triple(523.25, 0.0, 1.35), Triple(783.99, 0.04, 1.30)),
            totalDurationSec = 1.45,
        )
        play(pcm, volumePercent)
    }

    fun playEndChime(volumePercent: Int) {
        val pcm = buildChimePCM(
            notes = listOf(Triple(659.25, 0.0, 0.70), Triple(783.99, 0.22, 0.95)),
            totalDurationSec = 1.25,
        )
        play(pcm, volumePercent)
    }

    private fun play(pcm: ShortArray, volumePercent: Int) {
        runCatching {
            track?.run {
                runCatching { stop() }
                release()
            }
            val sampleRate = 44_100
            val bytes = pcm.size * 2
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bytes)
                .build()
            t.write(pcm, 0, pcm.size)
            val gain = (volumePercent.coerceIn(0, 100) / 100f)
            t.setVolume(gain)
            t.play()
            track = t
        }
    }

    private fun buildChimePCM(
        notes: List<Triple<Double, Double, Double>>,
        totalDurationSec: Double,
    ): ShortArray {
        val sampleRate = 44_100
        val count = (sampleRate * totalDurationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            var mixed = 0.0
            for ((freq, start, duration) in notes) {
                val local = t - start
                if (local < 0.0 || local >= duration) continue
                val attack = minOf(1.0, local / 0.035)
                val decay = exp(-3.4 * local / duration)
                val env = attack * decay
                val fund = sin(2.0 * PI * freq * local)
                val harm = 0.22 * sin(2.0 * PI * (freq * 2.0) * local) * exp(-5.0 * local)
                mixed += (fund + harm) * env * 0.28
            }
            val clamped = mixed.coerceIn(-1.0, 1.0)
            out[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
