package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight, zero-dependency, offline PCM synthesizer that produces crisp,
 * pleasant mechanical typewriter key-clicks during the brand splash typing animation
 * and a soft water-crystal shimmer when the tagline appears.
 *
 * Automatically respects silent/vibrate ringer mode and safely no-ops if audio hardware
 * is unavailable (e.g. headless test environments).
 */
class SplashTypingSoundPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val sampleRate = 22050
    private val keyClickSamples: ShortArray = buildKeyClickPcm()
    private val chimeSamples: ShortArray = buildTaglineChimePcm()
    private val activeTracks = mutableListOf<AudioTrack>()

    private fun isAudioAllowed(): Boolean {
        return try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am == null || am.ringerMode == AudioManager.RINGER_MODE_NORMAL
        } catch (_: Exception) {
            false
        }
    }

    fun playKeyClick(charIndex: Int = 0) {
        if (!isAudioAllowed()) return
        // Subtle pitch variation per keystroke for authentic typewriter feel
        val pitchScale = 0.96f + ((charIndex % 5) * 0.022f)
        playStaticPcm(keyClickSamples, rateHz = (sampleRate * pitchScale).toInt(), volume = 0.42f)
    }

    fun playTaglineRevealChime() {
        if (!isAudioAllowed()) return
        playStaticPcm(chimeSamples, rateHz = sampleRate, volume = 0.28f)
    }

    private fun playStaticPcm(samples: ShortArray, rateHz: Int, volume: Float) {
        try {
            val byteLen = samples.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rateHz)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteLen)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return
            }

            track.write(samples, 0, samples.size)
            track.setVolume(volume)
            track.play()

            synchronized(activeTracks) {
                // Keep at most 4 short tracks alive to avoid AudioTrack pool exhaustion
                while (activeTracks.size >= 4) {
                    val oldest = activeTracks.removeAt(0)
                    runCatching {
                        oldest.stop()
                        oldest.release()
                    }
                }
                activeTracks.add(track)
            }
        } catch (_: Throwable) {
            // Safe no-op on restricted audio hardware / unit tests
        }
    }

    fun release() {
        synchronized(activeTracks) {
            activeTracks.forEach { track ->
                runCatching {
                    track.stop()
                    track.release()
                }
            }
            activeTracks.clear()
        }
    }

    /**
     * Synthesizes a 26ms tactile typewriter key-click:
     * short crisp noise transient + damped woody resonance around 1.45 kHz.
     */
    private fun buildKeyClickPcm(): ShortArray {
        val durationMs = 26
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        val rng = Random(42)
        var lastNoise = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            // Fast tactile click envelope
            val clickEnv = exp(-t * 260.0)
            val bodyEnv = exp(-t * 145.0)
            // Filtered white noise burst for keycap snap
            val rawNoise = rng.nextDouble(-1.0, 1.0)
            val filteredNoise = 0.55 * rawNoise + 0.45 * lastNoise
            lastNoise = filteredNoise
            // Crisp mechanical body tone (two subtle resonances)
            val tone = 0.55 * sin(2.0 * PI * 1480.0 * t) + 0.30 * sin(2.0 * PI * 2850.0 * t)
            val sample = (0.58 * filteredNoise * clickEnv + 0.42 * tone * bodyEnv)
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.85).toInt().toShort()
        }
        return out
    }

    /**
     * Synthesizes a gentle 160ms crystal water-drop chord (C6 + G6) for tagline reveal.
     */
    private fun buildTaglineChimePcm(): ShortArray {
        val durationMs = 160
        val count = (sampleRate * durationMs) / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val attack = (t / 0.008).coerceAtMost(1.0)
            val decay = exp(-t * 22.0)
            val env = attack * decay
            val wave = 0.65 * sin(2.0 * PI * 1046.5 * t) + 0.35 * sin(2.0 * PI * 1568.0 * t)
            out[i] = ((wave * env).coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.7).toInt().toShort()
        }
        return out
    }
}
