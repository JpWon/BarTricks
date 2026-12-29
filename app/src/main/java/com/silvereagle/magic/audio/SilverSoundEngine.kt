package com.silvereagle.magic.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesizes realistic .999 fine American Silver Eagle harmonics and glass-tap transients
 * with zero external audio dependencies and low latency.
 *
 * A real 40.6mm pure silver dollar rings with distinctive high-Q bell partials (~4.3 kHz,
 * ~6.5 kHz, ~9.2 kHz, ~11.8 kHz) plus a crisp glass impact click.
 */
class SilverSoundEngine {

    private val sampleRate = 44100
    private val executor = Executors.newSingleThreadExecutor()

    private val entryClip: ShortArray by lazy { synthesizeGlassEntry() }
    private val clinkClip: ShortArray by lazy { synthesizeSilverClink() }
    private val flipClip: ShortArray by lazy { synthesizeCoinFlipPing() }
    private val exitClip: ShortArray by lazy { synthesizeExitRelease() }

    @Volatile
    var enabled: Boolean = true

    fun warmup() {
        executor.execute {
            entryClip.size
            clinkClip.size
            flipClip.size
            exitClip.size
        }
    }

    fun playGlassEntry() {
        if (!enabled) return
        playPcm(entryClip, volume = 0.92f)
    }

    fun playEdgeClink(intensity01: Float) {
        if (!enabled) return
        val vol = intensity01.coerceIn(0.18f, 1.0f)
        playPcm(clinkClip, volume = vol)
    }

    fun playCoinFlip() {
        if (!enabled) return
        playPcm(flipClip, volume = 0.85f)
    }

    fun playExitRelease() {
        if (!enabled) return
        playPcm(exitClip, volume = 0.90f)
    }

    fun release() {
        executor.shutdownNow()
    }

    private fun playPcm(samples: ShortArray, volume: Float) {
        executor.execute {
            try {
                val byteCount = samples.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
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
                    .setBufferSizeInBytes(byteCount)
                    .build()

                val scaled = if (volume >= 0.99f) {
                    samples
                } else {
                    ShortArray(samples.size) { i ->
                        (samples[i] * volume).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                }
                track.write(scaled, 0, scaled.size)
                track.play()

                val durationMs = (samples.size * 1000L) / sampleRate + 60L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Ignore audio focus / interrupted playback during rapid exits
            }
        }
    }

    /** Sharp glass penetration tap followed by a resonant pure-silver ring. */
    private fun synthesizeGlassEntry(): ShortArray {
        val durationSec = 0.42f
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        val rng = Random(406)

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            // Low-mid glass thump
            val glassThud = sin(2.0 * PI * 240.0 * t * exp(-18.0 * t)) * exp(-42.0 * t) * 0.55
            // Crisp glass click transient
            val clickNoise = (rng.nextDouble() * 2.0 - 1.0) * exp(-210.0 * t) * 0.35
            // .999 Silver Eagle harmonic partials
            val ring = (
                sin(2.0 * PI * 4280.0 * t) * 0.32 * exp(-9.5 * t) +
                    sin(2.0 * PI * 6490.0 * t) * 0.24 * exp(-11.0 * t) +
                    sin(2.0 * PI * 9140.0 * t) * 0.14 * exp(-14.5 * t) +
                    sin(2.0 * PI * 11850.0 * t) * 0.08 * exp(-18.0 * t)
                )
            val envAttack = (t / 0.002).coerceIn(0.0, 1.0)
            val sample = (glassThud + clickNoise + ring) * envAttack * 0.85
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Crisp bezel tap + subtle silver shimmer when bouncing off the screen edge. */
    private fun synthesizeSilverClink(): ShortArray {
        val durationSec = 0.22f
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        val rng = Random(999)

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val tap = sin(2.0 * PI * 1450.0 * t) * exp(-85.0 * t) * 0.42 +
                (rng.nextDouble() * 2.0 - 1.0) * exp(-260.0 * t) * 0.28
            val silver = (
                sin(2.0 * PI * 4320.0 * t) * 0.28 * exp(-19.0 * t) +
                    sin(2.0 * PI * 6580.0 * t) * 0.20 * exp(-23.0 * t) +
                    sin(2.0 * PI * 9210.0 * t) * 0.12 * exp(-28.0 * t)
                )
            val sample = (tap + silver) * 0.85
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Iconic thumb-flick Silver Eagle bell ping when flipping heads/tails. */
    private fun synthesizeCoinFlipPing(): ShortArray {
        val durationSec = 0.65f
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val shimmer = 1.0 + 0.12 * sin(2.0 * PI * 16.0 * t) // subtle spinning amplitude modulation
            val ping = (
                sin(2.0 * PI * 4295.0 * t) * 0.42 * exp(-5.0 * t) +
                    sin(2.0 * PI * 6510.0 * t) * 0.28 * exp(-6.5 * t) +
                    sin(2.0 * PI * 9170.0 * t) * 0.16 * exp(-8.5 * t) +
                    sin(2.0 * PI * 11900.0 * t) * 0.08 * exp(-11.0 * t)
                ) * shimmer
            val envAttack = (t / 0.0015).coerceIn(0.0, 1.0)
            val sample = ping * envAttack * 0.85
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }

    /** Double-tap glass exit clink as the coin drops back into reality. */
    private fun synthesizeExitRelease(): ShortArray {
        val durationSec = 0.34f
        val count = (sampleRate * durationSec).toInt()
        val out = ShortArray(count)
        val rng = Random(2025)

        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val sweep = sin(2.0 * PI * (680.0 - 340.0 * t) * t) * exp(-24.0 * t) * 0.35
            val click = (rng.nextDouble() * 2.0 - 1.0) * exp(-180.0 * t) * 0.25
            val ring = (
                sin(2.0 * PI * 4280.0 * t) * 0.30 * exp(-12.0 * t) +
                    sin(2.0 * PI * 6490.0 * t) * 0.22 * exp(-15.0 * t)
                )
            val sample = (sweep + click + ring) * 0.88
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
