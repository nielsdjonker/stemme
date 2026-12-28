package com.stemme.app.util

/**
 * Accumulates transcribed utterances into one transcript and inserts a blank
 * line (new paragraph) whenever the pause between two utterances is at least
 * [paragraphGapMs]. Pure logic, unit-testable on the JVM.
 */
class ParagraphFormatter(private val paragraphGapMs: Long = 2000L) {

    private val builder = StringBuilder()
    private var lastEndedAtMs: Long = 0L

    /** Appends [text]; [startedAtMs]/[endedAtMs] are wall-clock times of the utterance. */
    fun append(text: String, startedAtMs: Long, endedAtMs: Long): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return builder.toString()

        if (builder.isNotEmpty()) {
            val gap = startedAtMs - lastEndedAtMs
            builder.append(if (gap >= paragraphGapMs) "\n\n" else " ")
        }
        builder.append(trimmed)
        lastEndedAtMs = endedAtMs
        return builder.toString()
    }

    fun text(): String = builder.toString()

    fun isEmpty(): Boolean = builder.isEmpty()

    fun clear() {
        builder.setLength(0)
        lastEndedAtMs = 0L
    }
}
