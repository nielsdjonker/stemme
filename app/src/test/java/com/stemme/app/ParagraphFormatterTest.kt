package com.stemme.app

import com.stemme.app.util.ParagraphFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParagraphFormatterTest {

    @Test
    fun `short gaps join sentences with a space`() {
        val f = ParagraphFormatter(paragraphGapMs = 2000)
        f.append("Hei på deg.", startedAtMs = 0, endedAtMs = 1500)
        f.append("Hvordan går det?", startedAtMs = 2000, endedAtMs = 3500)
        assertEquals("Hei på deg. Hvordan går det?", f.text())
    }

    @Test
    fun `long gaps start a new paragraph`() {
        val f = ParagraphFormatter(paragraphGapMs = 2000)
        f.append("Første avsnitt.", startedAtMs = 0, endedAtMs = 1500)
        f.append("Nytt avsnitt.", startedAtMs = 4000, endedAtMs = 5000)
        assertEquals("Første avsnitt.\n\nNytt avsnitt.", f.text())
    }

    @Test
    fun `empty text is ignored`() {
        val f = ParagraphFormatter(2000)
        f.append("   ", 0, 100)
        assertTrue(f.isEmpty())
    }

    @Test
    fun `clear resets the accumulator`() {
        val f = ParagraphFormatter(2000)
        f.append("noe", 0, 100)
        f.clear()
        assertTrue(f.isEmpty())
        f.append("nytt", 0, 100)
        assertEquals("nytt", f.text())
    }
}
