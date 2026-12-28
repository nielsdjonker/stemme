package com.stemme.app.asr

import com.stemme.app.audio.AudioCapture
import com.stemme.app.util.ParagraphFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Glues microphone capture, whisper transcription and paragraph formatting
 * together. Capture runs on its own thread; whisper runs on a background
 * coroutine, one utterance at a time.
 */
class Transcriber(
    private val onTranscript: (String) -> Unit,
    private val onStatus: (Status) -> Unit,
) {

    enum class Status { LISTENING, TRANSCRIBING }

    @Volatile
    var languageCode: String = "no"

    private val formatter = ParagraphFormatter(paragraphGapMs = 2000L)
    private var engine: WhisperEngine? = null
    private var capture: AudioCapture? = null
    private var scope: CoroutineScope? = null

    val isRunning: Boolean
        get() = capture != null

    suspend fun start(modelPath: String) {
        if (capture != null) return
        val loaded = withContext(Dispatchers.Default) { WhisperEngine.load(modelPath) }
        engine = loaded

        val queue = Channel<Utterance>(Channel.UNLIMITED)
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = newScope

        newScope.launch {
            for (u in queue) {
                onStatus(Status.TRANSCRIBING)
                val text = loaded.transcribe(u.pcm, languageCode)
                if (text.isNotBlank()) {
                    formatter.append(text, u.startedAtMs, u.endedAtMs)
                    onTranscript(formatter.text())
                }
                onStatus(if (queue.isEmpty) Status.LISTENING else Status.TRANSCRIBING)
            }
        }

        capture = AudioCapture { pcm, start, end ->
            queue.trySend(Utterance(pcm, start, end))
        }.also { it.start() }
        onStatus(Status.LISTENING)
    }

    fun stop() {
        capture?.stop()
        capture = null
        scope?.cancel()
        scope = null
        engine?.close()
        engine = null
    }

    fun clear() {
        formatter.clear()
        onTranscript("")
    }

    fun currentText(): String = formatter.text()

    private data class Utterance(
        val pcm: FloatArray,
        val startedAtMs: Long,
        val endedAtMs: Long,
    )
}
