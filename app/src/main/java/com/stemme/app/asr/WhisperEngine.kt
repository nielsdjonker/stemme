package com.stemme.app.asr

import java.io.Closeable
import java.io.File

/**
 * Thin Kotlin wrapper around the whisper.cpp JNI bridge.
 * One instance holds one loaded model context; transcription calls are
 * serialized by the caller (see [Transcriber]).
 */
class WhisperEngine private constructor(private var handle: Long) : Closeable {

    fun transcribe(pcm: FloatArray, languageCode: String): String {
        if (handle == 0L || pcm.isEmpty()) return ""
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        return nativeTranscribe(handle, pcm, languageCode, threads)
    }

    override fun close() {
        if (handle != 0L) {
            nativeRelease(handle)
            handle = 0L
        }
    }

    companion object {
        init {
            System.loadLibrary("stemme_jni")
        }

        /** Loads a ggml whisper model; throws if the file is missing or invalid. */
        fun load(modelPath: String): WhisperEngine {
            val file = File(modelPath)
            require(file.exists()) { "Model not found: $modelPath" }
            val handle = nativeInit(file.absolutePath)
            check(handle != 0L) { "Could not load whisper model" }
            return WhisperEngine(handle)
        }

        @JvmStatic
        private external fun nativeInit(modelPath: String): Long

        @JvmStatic
        private external fun nativeTranscribe(
            handle: Long,
            pcm: FloatArray,
            language: String,
            threads: Int,
        ): String

        @JvmStatic
        private external fun nativeRelease(handle: Long)
    }
}
