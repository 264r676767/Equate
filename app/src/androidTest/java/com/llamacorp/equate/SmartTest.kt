package com.llamacorp.equate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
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
import com.llamacorp.equate.core.Basis
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.core.Selection
import com.llamacorp.equate.ui.MainActivity
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal

@RunWith(AndroidJUnit4::class)
class SmartTest {
    private val app get() = ApplicationProvider.getApplicationContext<EquateApp>()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private lateinit var activity: ActivityScenario<MainActivity>
    private val clip get() = app.getSystemService(ClipboardManager::class.java)

    @Before fun reset() {
        app.store.welcomed = true
        app.store.save(emptyList())
    }

    @After fun close() {
        if (::activity.isInitialized) activity.close()
    }

    private fun open() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        onView(withId(R.id.smart_convert)).check(matches(isCompletelyDisplayed())).perform(click())
    }

    private fun tap(id: Int) = onView(withId(id)).perform(click())

    private fun type(text: String) {
        onView(withId(R.id.smart_query)).perform(replaceText(text), closeSoftKeyboard())
    }

    private fun expect(id: Int, text: String) {
        val name = app.resources.getResourceEntryName(id)
        assertTrue("Missing $name = $text", device.wait(Until.hasObject(By.res(app.packageName, name).text(text)), 4500))
        onView(allOf(withId(id), withText(text))).check(matches(isCompletelyDisplayed()))
    }

    private fun result(text: String, apply: Boolean = false) {
        expect(R.id.smart_value, text)
        if (apply) onView(allOf(withId(R.id.smart_value), withText(text))).perform(click())
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("evidence") != "true") return
        val dir = File(app.getExternalFilesDir(null), "equate-evidence").apply { mkdirs() }
        device.waitForIdle(1000)
        device.dumpWindowHierarchy(File(dir, "$name.xml"))
        assertTrue(device.takeScreenshot(File(dir, "$name.png")))
    }

    @Test fun exampleUsesBothUnitsThenAppliesAndContinuesOnKeypad() {
        open()
        val sample = app.getString(R.string.smart_example_height)
        expect(R.id.smart_value, sample)
        capture("10-smart-examples")
        onView(allOf(withId(R.id.smart_value), withText(sample))).perform(click())
        result("172.72 cm")
        expect(R.id.smart_message, app.getString(R.string.smart_combined, "68", "in"))
        assertTrue(app.store.history().isEmpty())
        capture("11-smart-height")
        result("172.72 cm", true)
        expect(R.id.source_unit, "in")
        expect(R.id.input_value, "68")
        expect(R.id.target_unit, "cm")
        expect(R.id.result_value, "172.72")
        assertEquals(1, app.store.history().size)
        tap(R.id.plus_button)
        tap(R.id.two_button)
        expect(R.id.result_value, "177.8")
    }

    @Test fun chineseMixedUnitsSurviveRecreationAndRecall() {
        open()
        val question = "一小时三十分钟换秒"
        type(question)
        result("5400 s")
        activity.recreate()
        expect(R.id.smart_query, question)
        result("5400 s", true)
        expect(R.id.source_unit, "min")
        expect(R.id.target_unit, "s")
        expect(R.id.input_value, "90")
        expect(R.id.result_value, "5400")
        activity.close()
        activity = ActivityScenario.launch(MainActivity::class.java)
        tap(R.id.history)
        onView(withText("90 min")).perform(click())
        expect(R.id.result_value, "5400")
        tap(R.id.input_value)
        result("5400 s")
    }

    @Test fun clipboardNeedsExplicitPasteAndCopyPreservesPrecision() {
        open()
        val text = "10 in² to acres"
        activity.onActivity { clip.setPrimaryClip(ClipData.newPlainText("conversion", text)) }
        onView(withId(R.id.smart_query)).check(matches(withText("")))
        tap(R.id.smart_paste)
        expect(R.id.smart_query, text)
        result("1.59422507907e-6 ACRE")
        val description = app.getString(R.string.smart_copy, "1.59422507907e-6 ACRE")
        val icon = device.wait(Until.findObject(By.res(app.packageName, "smart_copy").desc(description)), 3000)
        assertNotNull(icon)
        icon!!.click()
        device.waitForIdle(800)
        activity.onActivity {
            val value = clip.primaryClip!!.getItemAt(0).text.toString().toBigDecimal()
            assertTrue(value.multiply(BigDecimal("6272640")).subtract(BigDecimal.TEN).abs() < BigDecimal("1e-110"))
        }
        assertTrue(app.store.history().isEmpty())
    }

    @Test fun ambiguousChoiceAndErrorsDoNotOverwriteDraft() {
        open()
        type("¥100 to USD")
        expect(R.id.smart_detail, app.getString(R.string.smart_resolve_currency))
        result("CNY100 to USD", true)
        expect(R.id.smart_query, "CNY100 to USD")
        expect(R.id.smart_message, app.getString(R.string.smart_source, "100", "CNY"))
        type("100kg to cm")
        expect(R.id.smart_detail, app.getString(R.string.smart_mismatch))
        type("-1 K to °F")
        expect(R.id.smart_detail, app.getString(R.string.below_zero))
        type("1/0m to cm")
        expect(R.id.smart_detail, app.getString(R.string.divide_zero))
        type("x".repeat(275))
        expect(R.id.smart_detail, app.getString(R.string.smart_limit))
        tap(R.id.smart_clear)
        expect(R.id.smart_message, app.getString(R.string.smart_examples))
        tap(R.id.smart_close)
        expect(R.id.source_unit, "USD")
        expect(R.id.input_value, "1")
        assertTrue(app.store.history().isEmpty())
    }

    @Test fun historicalMethodsNeverFallBackToAnotherTarget() {
        open()
        type("1975年1美元兑欧元 年均汇率")
        expect(R.id.smart_detail, app.getString(R.string.smart_rate_missing))
        type("1975年1美元换港币")
        val historical = requireNotNull(app.rates.state.value.book).convert(BigDecimal.ONE,
            Selection(Selection.PAST, "HKD", 1975, Basis.PURCHASING_POWER))
        result("${DecimalMath.display(historical)} HKD")
        capture("12-smart-historical")
        type("1975年1美元换港币 年均汇率")
        result("4.93516666658 HKD", true)
        expect(R.id.source_unit, "USD (1975)")
        expect(R.id.target_unit, "HKD")
        expect(R.id.result_value, "4.93516666658")
        tap(R.id.convert_button3)
        expect(R.id.result_value, "1.01715926333")
    }

    @Test fun suggestionsUseLocalHistoryAndRespectTheNewTarget() {
        open()
        type("1500米")
        result("1.5 km")
        expect(R.id.smart_reason, app.getString(R.string.smart_scale))
        type("1500米换英尺")
        result("4921.25984252 ft", true)
        tap(R.id.smart_convert)
        type("1m")
        expect(R.id.smart_reason, app.getString(R.string.smart_recent))
        result("3.28083989501 ft")
        type("1m to nm")
        result("1000000000 nm", true)
        expect(R.id.target_unit, "nm")
        expect(R.id.result_value, "1000000000")
    }

    @Test fun selectedArithmeticContinuesFromTotal() {
        open()
        type("10+5×2 kg to g")
        result("20000 g", true)
        expect(R.id.input_value, "20")
        assertEquals("10+5×2", app.store.history().first().draft.input)
        tap(R.id.multiply_button)
        tap(R.id.two_button)
        expect(R.id.input_value, "20×2")
        expect(R.id.result_value, "40000")
    }

    @Test fun firstResultIsTappableWhileTypingInLandscape() {
        open()
        try {
            device.setOrientationLeft()
            val end = SystemClock.elapsedRealtime() + 6_000
            while (app.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE &&
                SystemClock.elapsedRealtime() < end) SystemClock.sleep(40)
            assertEquals(Configuration.ORIENTATION_LANDSCAPE, app.resources.configuration.orientation)
            onView(withId(R.id.smart_query)).perform(click(), replaceText("1½ cups to mL"))
            result("354.88235475 mL")
            device.waitForIdle(1100)
            onView(allOf(withId(R.id.smart_value), withText("354.88235475 mL"))).check { view, failure ->
                if (failure != null) throw failure
                val available = Rect()
                view.getWindowVisibleDisplayFrame(available)
                val position = IntArray(2)
                view.getLocationOnScreen(position)
                assertTrue("The keyboard covers the first result", position[1] + view.height <= available.bottom)
            }
            capture("13-smart-landscape")
            result("354.88235475 mL", true)
            expect(R.id.target_unit, "mL")
            expect(R.id.result_value, "354.88235475")
        } finally {
            device.setOrientationNatural()
            device.waitForIdle(1100)
            device.unfreezeRotation()
        }
    }

    @Test fun firstLaunchViaShareWaitsForWelcomeOnlyOnce() {
        app.store.welcomed = false
        activity = ActivityScenario.launch(Intent(app, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "1500m")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        onView(allOf(withId(android.R.id.button1), withText("OK"))).perform(click())
        result("1.5 km")
        assertTrue(app.store.history().isEmpty())
        activity.recreate()
        result("1.5 km", true)
        activity.recreate()
        expect(R.id.result_value, "1.5")
        assertFalse(device.hasObject(By.res(app.packageName, "smart_query")))
    }

    @Test fun systemTextSelectionProvidesPreviewOnly() {
        activity = ActivityScenario.launch(Intent(app, MainActivity::class.java).apply {
            action = Intent.ACTION_PROCESS_TEXT
            type = "text/plain"
            putExtra(Intent.EXTRA_PROCESS_TEXT, "10+5×2平方英寸换英亩")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        result("3.18845015815e-6 ACRE")
        assertTrue(app.store.history().isEmpty())
        tap(R.id.smart_close)
        expect(R.id.source_unit, "USD")
    }
}
