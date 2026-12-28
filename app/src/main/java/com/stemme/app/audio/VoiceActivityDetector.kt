package com.stemme.app.audio

import kotlin.math.max
import kotlin.math.sqrt

/**
 * Energy based voice activity detector that cuts a stream of 16-bit PCM
 * frames into utterances. Pure logic (no Android APIs) so it can be unit
 * tested on the JVM with synthetic audio.
 *
 * RMS values are normalized to 0..1 (int16 samples / 32768).
 */
class VoiceActivityDetector(
    private val sampleRate: Int = 16_000,
    private val silenceEndMs: Long = 700,
    private val minUtteranceMs: Long = 400,
    private val maxUtteranceMs: Long = 12_000,
    private val prerollFrames: Int = 10,
) {

    companion object {
        private const val MIN_THRESHOLD = 0.006f
        private const val NOISE_FACTOR = 3.0f
        private const val CONTINUE_FACTOR = 0.6f
        private const val NOISE_ADAPT = 0.02f
        private const val MAX_NOISE_FLOOR = 0.05f
    }

    private var noiseFloor = 0.003f
    private var inSpeech = false
    private var silenceMs = 0L
    private var utteranceStartMs = 0L
    private var lastSpeechMs = 0L
    private val preroll = ArrayDeque<ShortArray>()
    private val utterance = FloatBuffer(sampleRate * 2)

    /** Feeds one frame; [onUtterance] fires with pcm, start time and end time (ms). */
    fun process(
        frame: ShortArray,
        count: Int,
        nowMs: Long,
        onUtterance: (pcm: FloatArray, startedAtMs: Long, endedAtMs: Long) -> Unit,
    ) {
        if (count <= 0) return
        var sum = 0.0
        for (i in 0 until count) {
            val s = frame[i] / 32768.0
            sum += s * s
        }
        val rms = sqrt(sum / count).toFloat()
        val frameMs = count * 1000L / sampleRate
        val threshold = max(MIN_THRESHOLD, noiseFloor * NOISE_FACTOR)

        if (!inSpeech) {
            if (rms < threshold) {
                noiseFloor += (rms - noiseFloor) * NOISE_ADAPT
                noiseFloor = noiseFloor.coerceIn(0.0005f, MAX_NOISE_FLOOR)
            }
            preroll.addLast(frame.copyOf(count))
            if (preroll.size > prerollFrames) preroll.removeFirst()
            if (rms > threshold) {
                inSpeech = true
                silenceMs = 0
                lastSpeechMs = nowMs
                utteranceStartMs = nowMs - preroll.size * frameMs
                utterance.clear()
                for (f in preroll) utterance.add(f, f.size)
                preroll.clear()
            }
        } else {
            utterance.add(frame, count)
            if (rms > threshold * CONTINUE_FACTOR) {
                silenceMs = 0
                lastSpeechMs = nowMs
            } else {
                silenceMs += frameMs
            }
            val durationMs = utterance.size * 1000L / sampleRate
            if (silenceMs >= silenceEndMs || durationMs >= maxUtteranceMs) {
                if (durationMs >= minUtteranceMs) {
                    onUtterance(utterance.toArray(), utteranceStartMs, lastSpeechMs)
                }
                inSpeech = false
                silenceMs = 0
                utterance.clear()
            }
        }
    }

    fun reset() {
        inSpeech = false
        silenceMs = 0
        preroll.clear()
        utterance.clear()
    }

    private class FloatBuffer(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity)
        var size = 0
            private set

        fun add(src: ShortArray, count: Int) {
            ensure(size + count)
            for (i in 0 until count) data[size++] = src[i] / 32768f
        }

        fun clear() {
            size = 0
        }

        fun toArray(): FloatArray = data.copyOf(size)

        private fun ensure(capacity: Int) {
            if (capacity <= data.size) return
            var newSize = data.size
            while (newSize < capacity) newSize *= 2
            data = data.copyOf(newSize)
        }
    }
}
