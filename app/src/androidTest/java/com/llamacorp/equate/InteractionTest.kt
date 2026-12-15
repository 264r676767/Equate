package com.llamacorp.equate

import android.content.ClipboardManager
import android.content.res.Configuration
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onData
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.google.android.material.color.DynamicColors
import com.llamacorp.equate.core.Category
import com.llamacorp.equate.data.Sync
import com.llamacorp.equate.ui.MainActivity
import com.llamacorp.equate.ui.buttons
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.equalTo
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.math.MathContext

@RunWith(AndroidJUnit4::class)
class InteractionTest {
    private val app get() = ApplicationProvider.getApplicationContext<EquateApp>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val device get() = UiDevice.getInstance(instrumentation)
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun start() {
        app.store.welcomed = true
        app.store.save(emptyList())
        scenario = ActivityScenario.launch(MainActivity::class.java)
        onView(withText("Currency")).check(matches(isCompletelyDisplayed()))
    }

    @After fun stop() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun tap(vararg ids: Int) = ids.forEach { onView(withId(it)).perform(click()) }
    private fun tab(text: String) = onView(withText(text)).perform(click())
    private fun row(name: String) = onView(allOf(withId(android.R.id.text1), withText(name))).perform(click())
    private fun checkText(id: Int, expected: String) = onView(withId(id)).check(matches(withText(expected)))
    private fun category(name: String) {
        tap(R.id.all_categories)
        onData(equalTo(name)).perform(click())
    }

    @Test fun expressionCopyHistoryAndColdRecall() {
        tab("Area")
        tap(R.id.one_button, R.id.zero_button, R.id.plus_button, R.id.five_button,
            R.id.multiply_button, R.id.two_button, R.id.convert_button4)
        checkText(R.id.calculated, "= 20")
        checkText(R.id.result_value, "3.18845015815e-6")
        tap(R.id.result_value)
        scenario.onActivity {
            val text = it.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text
            val expected = BigDecimal(20).divide(BigDecimal(6272640), MathContext.DECIMAL128)
            assertTrue(text.toString().toBigDecimal().subtract(expected).abs() < BigDecimal("1e-38"))
        }
        scenario.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        tap(R.id.history)
        onView(withText("10+5×2 IN²")).perform(click())
        checkText(R.id.input_value, "10+5×2")
        checkText(R.id.target_unit, "ACRE")
        checkText(R.id.result_value, "3.18845015815e-6")
        tap(R.id.equals_button)
        checkText(R.id.input_value, "20")
    }

    @Test fun searchInChineseSymbolAndRecreation() {
        tab("Length")
        tap(R.id.convert_button10)
        onView(withId(R.id.search)).perform(replaceText("纳米"), closeSoftKeyboard())
        onView(withText("Nanometers")).check(matches(isCompletelyDisplayed()))
        scenario.recreate()
        checkText(R.id.search, "纳米")
        row("Nanometers")
        scenario.recreate()
        checkText(R.id.source_unit, "nm")
        checkText(R.id.result_value, "1e-9")
        tap(R.id.to_action)
        onView(withId(R.id.search)).perform(replaceText("km"), closeSoftKeyboard())
        row("Kilometers")
        checkText(R.id.target_unit, "km")
        checkText(R.id.result_value, "1e-12")
        tab("Weight")
        tab("Length")
        checkText(R.id.source_unit, "nm")
        checkText(R.id.target_unit, "km")
    }

    @Test fun annualRatesAreIndependentAndCanBeReset() {
        tap(R.id.convert_button6, R.id.second_segment)
        row("1975")
        tap(R.id.convert_button9)
        checkText(R.id.result_value, "4.93516666658")
        tap(R.id.convert_button3)
        checkText(R.id.result_value, "1.01715926333")
        scenario.recreate()
        checkText(R.id.source_unit, "USD (1975)")
        checkText(R.id.result_value, "1.01715926333")
        tap(R.id.convert_button6, R.id.normal_rates)
        checkText(R.id.source_unit, "USD")
        checkText(R.id.target_unit, "CAD")
    }

    @Test fun offlineRefreshKeepsLastVerifiedSnapshot() {
        val saved = app.rates.state.value
        tap(R.id.detail_action, android.R.id.button1)
        if (saved.sync == Sync.OFFLINE) {
            onView(withText(containsString("Offline"))).check(matches(isCompletelyDisplayed()))
            assertEquals(saved.book?.latest, app.rates.state.value.book?.latest)
        }
        tap(android.R.id.button2)
        assertNotNull(app.rates.state.value.book)
        tap(R.id.convert_button6)
        onView(withId(R.id.search)).perform(replaceText("1990"), closeSoftKeyboard())
        row("1990")
        checkText(R.id.source_unit, "USD (1990)")
        checkText(R.id.convert_button6, "USD/[1990]")
    }

    @Test fun invalidInputsRecoverAndFiftyDigitsSurvive() {
        tab("Length")
        tap(R.id.one_button, R.id.divide_button, R.id.zero_button)
        checkText(R.id.result_value, "Cannot divide by zero")
        tap(R.id.clear_button)
        scenario.onActivity { screen ->
            val nine = screen.findViewById<View>(R.id.nine_button)
            repeat(50) { nine.performClick() }
        }
        checkText(R.id.input_value, "9".repeat(50))
        scenario.recreate()
        checkText(R.id.input_value, "9".repeat(50))
        tap(R.id.clear_button, R.id.two_button, R.id.plus_button,
            R.id.plus_button, R.id.multiply_button, R.id.three_button, R.id.equals_button)
        checkText(R.id.input_value, "6")
        category("Temperature")
        tap(R.id.minus_button, R.id.three_button, R.id.zero_button, R.id.zero_button)
        checkText(R.id.result_value, "Below absolute zero")
        tap(R.id.clear_button)
        checkText(R.id.result_value, "32")
    }

    @Test fun longPressSwapAndSmartParentheses() {
        tab("Length")
        onView(withId(R.id.convert_button3)).perform(longClick())
        checkText(R.id.source_unit, "cm")
        tap(R.id.convert_button1, R.id.paren_button, R.id.two_button, R.id.plus_button,
            R.id.three_button, R.id.paren_button, R.id.multiply_button, R.id.two_button)
        checkText(R.id.input_value, "(2+3)×2")
        checkText(R.id.result_value, "0.1")
        tap(R.id.swap)
        checkText(R.id.source_unit, "m")
        checkText(R.id.target_unit, "cm")
        checkText(R.id.input_value, "0.1")
        checkText(R.id.result_value, "10")
    }

    @Test fun allCategoriesKeepThirtyButtonsVisible() {
        for (item in Category.entries) {
            category(item.title)
            checkText(R.id.source_unit, item.initial.from)
            checkText(R.id.target_unit, item.initial.to)
            checkKeyboard()
        }
    }

    @Test fun actualRotationKeepsVintageValueAndDirection() {
        tap(R.id.convert_button6)
        row("1975")
        tap(R.id.convert_button9, R.id.one_button, R.id.zero_button)
        val before = app.resources.configuration.orientation
        val initialValue = device.findObject(By.res(app.packageName, "result_value")).text
        try {
            device.setOrientationLeft()
            waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)
            checkText(R.id.source_unit, "USD (1975)")
            checkText(R.id.target_unit, "HKD")
            checkText(R.id.input_value, "10")
            checkText(R.id.result_value, initialValue)
            checkKeyboard()
        } finally {
            device.setOrientationNatural()
            waitForOrientation(before)
            device.unfreezeRotation()
        }
        checkText(R.id.result_value, initialValue)
        checkKeyboard()
    }

    @Test fun compactSearchAllowsPickingWhileTypingInLandscape() {
        val before = app.resources.configuration.orientation
        try {
            device.setOrientationLeft()
            waitForOrientation(Configuration.ORIENTATION_LANDSCAPE)
            tap(R.id.convert_button6)
            onView(withId(R.id.search)).perform(click(), replaceText("1975"))
            device.waitForIdle(900)
            onView(allOf(withId(android.R.id.text1), withText("1975"))).check(matches(isCompletelyDisplayed()))
            row("1975")
            checkText(R.id.source_unit, "USD (1975)")
            tap(R.id.convert_button9)
            checkText(R.id.target_unit, "HKD")
            checkKeyboard()
        } finally {
            device.setOrientationNatural()
            waitForOrientation(before)
            device.unfreezeRotation()
        }
    }

    @Test fun changeAppearancePreservesExpressionAndRestoresDefaults() {
        val originalDynamic = app.store.dynamic
        val originalHaptics = app.store.haptics
        val originalTheme = app.store.nightMode
        val dynamicAvailable = DynamicColors.isDynamicColorAvailable()
        try {
            tab("Area")
            tap(R.id.two_button, R.id.zero_button, R.id.zero_button, R.id.plus_button,
                R.id.one_button, R.id.zero_button, R.id.percent_button, R.id.settings)
            tap(R.id.dark_theme, R.id.haptics)
            if (dynamicAvailable) tap(R.id.dynamic)
            tap(android.R.id.button1)
            device.waitForIdle(900)
            assertEquals(!originalHaptics, app.store.haptics)
            assertEquals(AppCompatDelegate.MODE_NIGHT_YES, app.store.nightMode)
            if (dynamicAvailable) assertEquals(!originalDynamic, app.store.dynamic)
            checkText(R.id.input_value, "200+10%")
            checkText(R.id.calculated, "= 220")
            checkKeyboard()
            tap(R.id.settings, R.id.system_theme, R.id.haptics)
            if (dynamicAvailable) tap(R.id.dynamic)
            tap(android.R.id.button1)
            device.waitForIdle(900)
            checkText(R.id.input_value, "200+10%")
            assertEquals(originalHaptics, app.store.haptics)
            assertEquals(originalDynamic, app.store.dynamic)
        } finally {
            app.store.haptics = originalHaptics
            app.store.dynamic = originalDynamic
            app.store.nightMode = originalTheme
            instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(originalTheme) }
        }
    }

    @Test fun extendedTargetPreviewAndHistoryClearing() {
        tab("Length")
        tap(R.id.convert_button10, R.id.second_segment)
        onView(withId(R.id.search)).perform(replaceText("nm"), closeSoftKeyboard())
        onView(withText("1 m = 1000000000 nm")).check(matches(isCompletelyDisplayed()))
        row("Nanometers")
        checkText(R.id.target_unit, "nm")
        checkText(R.id.result_value, "1000000000")
        tap(R.id.history, android.R.id.button3, android.R.id.button1)
        assertTrue(app.store.history().isEmpty())
        tap(R.id.history)
        onView(withText(R.string.history_empty)).check(matches(isCompletelyDisplayed()))
        tap(android.R.id.button2)
    }

    private fun waitForOrientation(wanted: Int) {
        val deadline = android.os.SystemClock.elapsedRealtime() + 6000
        while (app.resources.configuration.orientation != wanted && android.os.SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            android.os.SystemClock.sleep(40)
        }
        assertEquals(wanted, app.resources.configuration.orientation)
        assertTrue(device.wait(Until.hasObject(By.res(app.packageName, "source_unit")), 5000))
        device.waitForIdle(800)
    }

    private fun checkKeyboard() {
        instrumentation.waitForIdleSync()
        scenario.onActivity { activity ->
            val units = activity.findViewById<ViewGroup>(R.id.units).buttons()
            val keys = activity.findViewById<ViewGroup>(R.id.keypad).buttons()
            assertEquals(10, units.size)
            assertEquals(20, keys.size)
            (units + keys).forEach { button ->
                val id = activity.resources.getResourceEntryName(button.id)
                val bounds = Rect()
                assertTrue("Missing $id", button.getGlobalVisibleRect(bounds))
                assertTrue("Clipped $id: $bounds", bounds.width() >= button.width - 1 && bounds.height() >= button.height - 1)
                if (button is TextView) {
                    val text = button.layout
                    assertEquals("Rows for $id", 1, text.lineCount)
                    assertEquals("Ellipsis in $id", 0, text.getEllipsisCount(0))
                    assertTrue("Text overflows $id: ${button.text}",
                        text.getLineWidth(0) <= button.width - button.compoundPaddingLeft - button.compoundPaddingRight + 2)
                }
            }
        }
    }
}
