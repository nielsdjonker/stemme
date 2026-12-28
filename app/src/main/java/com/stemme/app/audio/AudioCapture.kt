package com.stemme.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlin.math.max

/**
 * Records microphone audio and cuts it into utterances using
 * [VoiceActivityDetector]. Light on CPU: one 32 ms frame at a time.
 */
class AudioCapture(
    private val onUtterance: (pcm: FloatArray, startedAtMs: Long, endedAtMs: Long) -> Unit,
) {

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val FRAME_SIZE = 512 // 32 ms
    }

    @Volatile
    private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread(::captureLoop, "AudioCapture").apply { start() }
    }

    fun stop() {
        running = false
        thread?.join(2_000)
        thread = null
    }

    @SuppressLint("MissingPermission")
    private fun captureLoop() {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = max(minBuf, FRAME_SIZE * 2 * 10)
        var record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            record = AudioRecord(
                MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize
            )
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return
        }

        record.startRecording()
        val frame = ShortArray(FRAME_SIZE)
        val vad = VoiceActivityDetector(sampleRate = SAMPLE_RATE)

        try {
            while (running) {
                val read = record.read(frame, 0, FRAME_SIZE)
                if (read <= 0) continue
                vad.process(frame, read, SystemClock.elapsedRealtime(), onUtterance)
            }
        } finally {
            try {
                record.stop()
            } catch (_: IllegalStateException) {
            }
            record.release()
        }
    }
}
