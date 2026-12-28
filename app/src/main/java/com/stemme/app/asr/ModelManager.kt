package com.stemme.app.asr

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads the multilingual whisper model once on first use and keeps it in
 * the app's private storage so everything runs offline afterwards.
 * Three model sizes can be selected at runtime; the choice is persisted.
 */
class ModelManager(private val context: Context) {

    data class Model(
        val id: String,
        val label: String,
        val fileName: String,
        val url: String,
        val approxMb: Int,
    )

    companion object {
        private const val BASE_URL =
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/"

        val MODELS = listOf(
            Model("tiny", "Tiny · fastest", "ggml-tiny.bin", BASE_URL + "ggml-tiny.bin", 75),
            Model("base", "Base · balanced", "ggml-base.bin", BASE_URL + "ggml-base.bin", 142),
            Model("small", "Small · most accurate", "ggml-small.bin", BASE_URL + "ggml-small.bin", 466),
        )

        // Measured on a Norwegian test video (WER): small 27.8%, base 42.4%.
        private const val DEFAULT_MODEL_ID = "small"

        fun forId(id: String?): Model =
            MODELS.firstOrNull { it.id == id } ?: MODELS.first { it.id == DEFAULT_MODEL_ID }
    }

    private val prefs = context.getSharedPreferences("stemme", Context.MODE_PRIVATE)

    var selected: Model
        get() = forId(prefs.getString("model_id", null))
        set(value) {
            prefs.edit().putString("model_id", value.id).apply()
        }

    val modelFile: File
        get() = File(context.filesDir, "models/${selected.fileName}")

    fun isReady(): Boolean =
        modelFile.exists() && modelFile.length() > selected.approxMb * 0.7 * 1024 * 1024

    fun isReady(model: Model): Boolean {
        val f = File(context.filesDir, "models/${model.fileName}")
        return f.exists() && f.length() > model.approxMb * 0.7 * 1024 * 1024
    }

    /** Ensures the selected model exists; [onProgress] receives 0..100 while downloading. */
    suspend fun ensure(onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        if (isReady()) return@withContext modelFile
        download(selected, onProgress)
    }

    fun download(model: Model, onProgress: (Int) -> Unit): File {
        val target = File(context.filesDir, "models/${model.fileName}")
        val dir = target.parentFile ?: throw IOException("No model directory")
        dir.mkdirs()
        val part = File(dir, "${model.fileName}.part")

        val conn = URL(model.url).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            if (conn.responseCode !in 200..299) {
                throw IOException("Model download failed: HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong
            var written = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        written += n
                        if (total > 0) onProgress(((written * 100) / total).toInt())
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        if (!part.renameTo(target)) throw IOException("Could not finalize model file")
        if (!isReady(model)) throw IOException("Downloaded model is incomplete")
        onProgress(100)
        return target
    }
}
