package com.stemme.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stemme.app.asr.WhisperEngine
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs the real whisper.cpp JNI engine on the device with pre-pushed test
 * material (app files dir, since /data/local/tmp is not readable by the app):
 *   adb exec-in run-as com.stemme.app sh -c 'cat > files/ggml-base.bin' < ggml-base.bin
 */
@RunWith(AndroidJUnit4::class)
class WhisperOnDeviceTest {

    private val files: File =
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .targetContext.filesDir
    private val model = File(files, "models/ggml-base.bin")

    @Test
    fun transcribesEnglishClips() {
        val wav = File(files, "jfk_en_16k.wav")
        assumeTrue("model/wav not pushed", model.exists() && wav.exists())

        val pcm = readWav16kMono(wav)
        WhisperEngine.load(model.absolutePath).use { engine ->
            val text = engine.transcribe(pcm, "en").lowercase()
            println("EN TRANSCRIPT: $text")
            assertTrue("expected 'country' in: $text", text.contains("country"))
        }
    }

    @Test
    fun transcribesNorwegianClips() {
        val wav = File(files, "norsk_test_16k.wav")
        assumeTrue("model/wav not pushed", model.exists() && wav.exists())

        val pcm = readWav16kMono(wav)
        WhisperEngine.load(model.absolutePath).use { engine ->
            val text = engine.transcribe(pcm, "no")
            println("NO TRANSCRIPT: $text")
            assertTrue("expected non-blank Norwegian transcript", text.isNotBlank())
        }
    }

    /** Minimal RIFF parser for 16-bit PCM mono WAV files. */
    private fun readWav16kMono(file: File): FloatArray {
        val bytes = file.readBytes()
        var offset = 12
        var dataOffset = -1
        var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = (bytes[offset + 4].toInt() and 0xff) or
                ((bytes[offset + 5].toInt() and 0xff) shl 8) or
                ((bytes[offset + 6].toInt() and 0xff) shl 16) or
                ((bytes[offset + 7].toInt() and 0xff) shl 24)
            if (id == "data") {
                dataOffset = offset + 8
                dataSize = size
                break
            }
            offset += 8 + size + (size and 1)
        }
        require(dataOffset >= 0) { "No data chunk in WAV" }
        val samples = dataSize / 2
        val out = FloatArray(samples)
        for (i in 0 until samples) {
            val lo = bytes[dataOffset + 2 * i].toInt() and 0xff
            val hi = bytes[dataOffset + 2 * i + 1].toInt()
            out[i] = (((hi shl 8) or lo).toShort()) / 32768f
        }
        return out
    }
}
