package com.llamacorp.equate

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.llamacorp.equate.core.RegionRules
import com.llamacorp.equate.core.DecimalMath
import com.llamacorp.equate.core.Selection
import com.llamacorp.equate.data.Sync
import com.llamacorp.equate.ui.MainActivity
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegionalUiTest {
    private val app get() = ApplicationProvider.getApplicationContext<EquateApp>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val device get() = UiDevice.getInstance(instrumentation)
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before fun setup() {
        app.store.welcomed = true
        app.store.save(emptyList())
        app.store.favorites = emptyList()
        instrumentation.runOnMainSync { app.language.select(RegionRules.SYSTEM) }
    }

    @After fun finish() {
        instrumentation.runOnMainSync { app.language.select(RegionRules.SYSTEM) }
        instrumentation.waitForIdleSync()
        if (::scenario.isInitialized) scenario.close()
        app.store.favorites = emptyList()
    }

    private fun tap(vararg ids: Int) = ids.forEach { onView(withId(it)).perform(click()) }
    private fun text(id: Int, expected: String) = onView(withId(id)).check(matches(withText(expected)))
    private fun visible(label: String) {
        assertTrue("Expected $label", device.wait(Until.hasObject(By.text(label)), 8000))
    }
    private fun choose(name: String) {
        onView(withId(R.id.language_button)).perform(scrollTo(), click())
        onView(allOf(withId(android.R.id.text1), withText(name))).perform(scrollTo(), click())
    }

    @Test fun welcomeAndSettingsSwitchWithoutLosingAnExpression() {
        app.store.welcomed = false
        scenario = ActivityScenario.launch(MainActivity::class.java)
        choose("简体中文")
        visible("欢迎使用 Equate")
        assertEquals("zh-Hans", app.language.state.value.mode)
        text(android.R.id.button1, "OK")
        tap(android.R.id.button1)
        visible("面积")
        onView(withText("Area")).perform(click())
        tap(R.id.convert_button1, R.id.one_button, R.id.zero_button, R.id.convert_button4)
        text(R.id.source_unit, "IN²")
        text(R.id.target_unit, "ACRE")
        tap(R.id.settings)
        choose("繁體中文")
        visible("設定")
        tap(android.R.id.button1)
        visible("面積")
        text(R.id.input_value, "10")
        text(R.id.target_unit, "ACRE")
        scenario.recreate()
        assertEquals("zh-Hant", app.language.state.value.mode)
        onView(withText("Length")).perform(click())
        tap(R.id.convert_button10)
        visible("奈米")
        onView(allOf(withId(android.R.id.text1), withText("Nanometers"))).perform(click())
        text(R.id.source_unit, "nm")
        tap(R.id.settings)
        choose("English")
        visible("Settings")
        tap(android.R.id.button1)
        text(R.id.source_unit, "nm")
        onView(withText("Area")).perform(click())
        text(R.id.input_value, "10")
        assertTrue(app.store.history().any { it.draft.input == "10" && it.draft.selection.to == "ACRE" })
    }

    @Test fun optInCanBeDeclinedAndSystemLanguageRestoredEvenOffline() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        // API 33+ may have an explicit OS per-app locale. Declining must preserve it.
        val previous = app.language.state.value
        tap(R.id.settings)
        onView(withId(R.id.language_button)).perform(scrollTo(), click())
        // Native windows replace one another during an OS language change. Locate each
        // dialog in the active accessibility tree instead of holding a stale Espresso root.
        fun nativeTap(id: String, label: String? = null) {
            val selector = By.res(if (id.startsWith("android:")) id else "com.llamacorp.equate:id/$id")
            if (label != null) selector.text(label)
            requireNotNull(device.wait(Until.findObject(selector), 8_000)) { "Missing $id" }.click()
        }
        nativeTap("language_auto")
        assertTrue(device.wait(Until.hasObject(By.textContains("Country.is")), 8_000))
        assertTrue(device.hasObject(By.textContains("GPS")))
        nativeTap("android:id/button2", "Cancel")
        assertTrue(device.wait(Until.gone(By.textContains("Country.is")), 8_000))
        assertEquals(previous, app.language.state.value)
        assertNull(app.language.state.value.region)
        if (app.rates.state.value.sync == Sync.OFFLINE) {
            nativeTap("language_auto")
            nativeTap("android:id/button1", "Enable")
            assertTrue(device.wait(Until.hasObject(By.res("com.llamacorp.equate:id/region_status")
                .textContains("unavailable")), 8_000))
            // Changing from an explicit OS locale to the system default can recreate
            // the underlying activity after the first "unavailable" message is emitted.
            device.waitForIdle(2_000)
            instrumentation.waitForIdleSync()
            assertEquals(RegionRules.IP, app.language.state.value.mode)
            assertTrue(app.language.state.value.failed)
        }
        nativeTap("language_system")
        // A disappearing window alone is not evidence that its click listener finished.
        visible("Settings")
        instrumentation.waitForIdleSync()
        assertEquals(RegionRules.SYSTEM, app.language.state.value.mode)
        nativeTap("android:id/button1", "Done")
        visible("Currency")
    }

    @Test fun marketAndDailyRatesHaveDistinctSourcesAndDoNotChangeMainDraft() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        tap(R.id.one_button, R.id.zero_button, R.id.market_button)
        text(R.id.market_attribution, "Rates by Exchangerate.dev")
        text(R.id.market_amount, "10")
        if (app.market.state.value.sheet == null && app.market.state.value.sync == Sync.OFFLINE) {
            text(R.id.market_result, "—")
        }
        tap(R.id.daily)
        text(R.id.market_attribution, "European Central Bank · Reference rates")
        onView(withId(R.id.market_amount)).perform(scrollTo(), replaceText("12,5"), closeSoftKeyboard())
        onView(allOf(withId(R.id.rate_code), withText("CNY"))).perform(scrollTo(), click())
        text(R.id.market_target, "CNY")
        val expected = app.rates.state.value.book!!.convert("12.5".toBigDecimal(), Selection("USD", "CNY"))
        text(R.id.market_result, "${DecimalMath.display(expected)} CNY")
        onView(withContentDescription("Pin CNY")).perform(scrollTo(), click())
        assertEquals(listOf("CNY"), app.store.favorites)
        scenario.recreate()
        text(R.id.market_amount, "12,5")
        text(R.id.market_target, "CNY")
        text(R.id.market_result, "${DecimalMath.display(expected)} CNY")
        onView(withId(R.id.market_swap)).perform(scrollTo(), click())
        text(R.id.market_base, "CNY")
        text(R.id.market_target, "USD")
        tap(R.id.intraday, android.R.id.button2)
        text(R.id.source_unit, "USD")
        text(R.id.target_unit, "EUR")
        text(R.id.input_value, "10")
        tap(R.id.detail_action)
        onView(withContentDescription("Unpin CNY")).perform(scrollTo(), click())
        assertTrue(app.store.favorites.isEmpty())
    }

    @Test fun historicalInputOpensASeparatePresentDayPreview() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        tap(R.id.convert_button6)
        onView(allOf(withId(android.R.id.text1), withText("1975"))).perform(click())
        tap(R.id.convert_button9, R.id.five_button, R.id.market_button)
        text(R.id.market_amount, "1")
        text(R.id.market_base, "USD")
        text(R.id.market_target, "HKD")
        tap(android.R.id.button2)
        text(R.id.source_unit, "USD (1975)")
        text(R.id.target_unit, "HKD")
        text(R.id.input_value, "5")
    }
}
