package com.stemme.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stemme.app.translate.WordTranslator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Exercises ML Kit on-device translation (first run downloads the models,
 * so this test needs the device to be online).
 */
@RunWith(AndroidJUnit4::class)
class TranslationOnDeviceTest {

    @Test
    fun translatesNorwegianWordToEnglish() {
        val result = translate("hund", from = "no", to = "en")
        println("NO->EN 'hund' = $result")
        assertTrue("expected 'dog' in: $result", result.lowercase().contains("dog"))
    }

    @Test
    fun translatesEnglishWordToNorwegian() {
        val result = translate("house", from = "en", to = "no")
        println("EN->NO 'house' = $result")
        assertTrue("expected 'hus' in: $result", result.lowercase().contains("hus"))
    }

    private fun translate(text: String, from: String, to: String): String {
        val latch = CountDownLatch(1)
        var result = ""
        var error: Exception? = null
        val translator = WordTranslator()
        translator.translate(
            text, from, to,
            onResult = {
                result = it
                latch.countDown()
            },
            onError = {
                error = it
                latch.countDown()
            },
        )
        assertTrue("translation timed out", latch.await(180, TimeUnit.SECONDS))
        translator.close()
        error?.let { throw it }
        assertFalse("empty translation", result.isBlank())
        return result
    }
}
