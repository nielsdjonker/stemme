package com.stemme.app.translate

import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

/**
 * On-device word/sentence translation between Norwegian and English using
 * ML Kit. Models are downloaded on first use and then work fully offline.
 */
class WordTranslator {

    private var translator: Translator? = null
    private var currentPair: Pair<String, String>? = null

    fun translate(
        text: String,
        sourceCode: String,
        targetCode: String,
        onResult: (String) -> Unit,
        onError: (Exception) -> Unit,
    ) {
        val source = toMlKit(sourceCode)
        val target = toMlKit(targetCode)
        val pair = source to target
        if (pair != currentPair) {
            translator?.close()
            translator = Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(source)
                    .setTargetLanguage(target)
                    .build()
            )
            currentPair = pair
        }
        val t = translator ?: return
        t.downloadModelIfNeeded()
            .addOnSuccessListener {
                t.translate(text)
                    .addOnSuccessListener { result -> onResult(result) }
                    .addOnFailureListener { e -> onError(asException(e)) }
            }
            .addOnFailureListener { e -> onError(asException(e)) }
    }

    private fun asException(e: Exception): Exception = e

    fun close() {
        translator?.close()
        translator = null
        currentPair = null
    }

    private fun toMlKit(code: String): String = when (code) {
        "no", "nb", "nn" -> TranslateLanguage.NORWEGIAN
        else -> TranslateLanguage.ENGLISH
    }
}
