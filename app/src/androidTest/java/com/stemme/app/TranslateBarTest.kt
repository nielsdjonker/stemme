package com.stemme.app

import android.text.SpannableString
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stemme.app.ui.SelectableTextView
import org.hamcrest.Matchers.containsString
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** End-to-end: select text in the transcript, tap translate, expect the dialog. */
@RunWith(AndroidJUnit4::class)
class TranslateBarTest {

    @Test
    fun selectingTextShowsTranslateBarAndTranslates() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val tv = activity.findViewById<SelectableTextView>(R.id.transcript)
                tv.setText("Jeg heter Niels", android.widget.TextView.BufferType.SPANNABLE)
                val text = tv.text as android.text.Spannable
                android.text.Selection.setSelection(text, 4, 9) // "heter"
            }

            onView(withId(R.id.translateBar)).check(matches(isDisplayed()))
            onView(withId(R.id.translateButton)).perform(click())

            var found = false
            for (i in 0 until 240) {
                try {
                    onView(withText(containsString("\u2192"))).check(matches(isDisplayed()))
                    found = true
                    break
                } catch (_: Exception) {
                    Thread.sleep(500)
                }
            }
            assertTrue("translation dialog did not appear", found)
        }
    }
}
