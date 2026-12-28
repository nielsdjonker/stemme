package com.stemme.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class VoiceActivityDetectorTest {

    private val sampleRate = 16_000
    private val frameSize = 512

    /** Generates frames of sine wave ([amp] = amplitude, 0 = silence), returns emitted utterances. */
    private fun run(frames: List<Float>): List<FloatArray> {
        val vad = VoiceActivityDetector(sampleRate = sampleRate)
        val utterances = mutableListOf<FloatArray>()
        var now = 0L
        val frame = ShortArray(frameSize)
        var phase = 0.0
        for (amp in frames) {
            for (i in 0 until frameSize) {
                phase += 2 * Math.PI * 220 / sampleRate
                frame[i] = (sin(phase) * amp * 32767).toInt().toShort()
            }
            now += frameSize * 1000L / sampleRate
            vad.process(frame, frameSize, now) { pcm, _, _ -> utterances.add(pcm) }
        }
        return utterances
    }

    @Test
    fun `speech followed by silence produces one utterance`() {
        val speech = List(30) { 0.2f }      // ~1 s of speech
        val silence = List(30) { 0f }       // ~1 s of silence
        val result = run(speech + silence)
        assertEquals(1, result.size)
        assertTrue("utterance should be non-trivial", result[0].size > sampleRate / 2)
    }

    @Test
    fun `pure silence produces nothing`() {
        val result = run(List(100) { 0f })
        assertTrue(result.isEmpty())
    }

    @Test
    fun `two utterances separated by a long pause are split`() {
        val speech = List(30) { 0.2f }
        val silence = List(60) { 0f }       // ~2 s
        val result = run(speech + silence + speech + silence)
        assertEquals(2, result.size)
    }
}
