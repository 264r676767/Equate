package com.llamacorp.equate

import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.llamacorp.equate.ui.MainActivity
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Black-box selectors use the Android accessibility hierarchy, including platform resource names. */
@RunWith(AndroidJUnit4::class)
class ContractTest {
    private val app get() = ApplicationProvider.getApplicationContext<EquateApp>()
    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private lateinit var scenario: ActivityScenario<MainActivity>
    private val collectEvidence get() = InstrumentationRegistry.getArguments().getString("evidence") == "true"

    @Before fun firstLaunch() {
        assertEquals(PACKAGE, app.packageName)
        app.store.welcomed = false
        app.store.save(emptyList())
        scenario = ActivityScenario.launch(MainActivity::class.java)
        val ok = node("android:id/button1", BUTTON, "OK")
        capture("01-welcome")
        ok.click()
        assertTrue(device.wait(Until.gone(By.res("android:id/button1")), WAIT))
    }

    @After fun closeActivity() {
        if (::scenario.isInitialized) scenario.close()
    }

    @Test fun subFeature1_1_historicalUsdThenHkdThenCad() {
        tab("Currency")
        unit(6, "USD/[1975]")
        val item = node("android:id/text1", TEXT, "1975")
        capture("02-years")
        item.click()
        unit(9, "➜ HKD")
        checkFx("HKD")
        capture("03-usd-hkd")
        unit(1, "USD")
        unit(1, "USD")
        unit(3, "➜ CAD")
        checkFx("CAD")
        capture("04-usd-cad")
    }

    @Test fun subFeature2_1_squareInchesToAcres() {
        tab("Area")
        unit(1, "IN²")
        button("one_button", "1").click()
        button("zero_button", "0").click()
        unit(4, "➜ ACRE")
        field("input_value", "10")
        field("source_unit", "IN²")
        field("target_unit", "ACRE")
        val result = field("result_value", "1.59422507907e-6").text.toBigDecimal()
        val expected = BigDecimal.TEN.divide(BigDecimal(43560 * 144), MathContext.DECIMAL128)
        assertTrue(result.subtract(expected).abs() < BigDecimal("5e-18"))
        capture("05-acres")
    }

    @Test fun subFeature3_1_lengthAndWeightPickers() {
        tab("Length")
        unit(10, "MORE…")
        val nm = node("android:id/text1", TEXT, "Nanometers")
        capture("06-length-list")
        nm.click()
        field("source_unit", "nm")
        field("target_unit", "m")
        field("result_value", "1e-9")
        capture("07-nanometers")
        tab("Weight")
        unit(10, "MORE…")
        val gr = node("android:id/text1", TEXT, "Grains")
        capture("08-weight-list")
        gr.click()
        field("source_unit", "gr")
        field("target_unit", "kg")
        field("result_value", "6.479891e-5")
        capture("09-grains")
    }

    private fun checkFx(target: String) {
        field("source_unit", "USD (1975)")
        field("target_unit", target)
        field("input_value", "1")
        val snapshot = requireNotNull(app.rates.state.value.book).latest
        // Independent calculation from raw official quotes. Also freeze both baseline outputs.
        val expected = BigDecimal("321.943").multiply(snapshot.perEuro.getValue(target))
            .divide(BigDecimal("53.8").multiply(snapshot.perEuro.getValue("USD")), MathContext.DECIMAL128)
        val text = expected.round(MathContext(12, RoundingMode.HALF_EVEN)).stripTrailingZeros().toPlainString()
        if (snapshot.date.toString() == "2026-12-11") {
            assertEquals(if (target == "HKD") "46.872085964" else "8.5856481045", text)
        }
        val result = field("result_value", text).text.toBigDecimal()
        assertTrue(result.subtract(expected).abs().divide(expected, MathContext.DECIMAL128) < BigDecimal("5e-12"))
    }

    private fun unit(index: Int, text: String) = button("convert_button$index", text).click()
    private fun button(id: String, text: String) = node("$PACKAGE:id/$id", BUTTON, text)
    private fun field(id: String, text: String) = node("$PACKAGE:id/$id", TEXT, text)
    private fun tab(label: String) = node(null, TEXT, label).click()

    private fun node(id: String?, klass: String, text: String): UiObject2 {
        val selector: BySelector = By.clazz(klass).text(text)
        if (id != null) selector.res(id)
        val view = device.wait(Until.findObject(selector), WAIT)
            ?: throw AssertionError("Not visible: $id / $klass / $text")
        assertEquals(klass, view.className)
        assertEquals(text, view.text)
        if (id != null) assertEquals(id, view.resourceName)
        assertTrue(view.isEnabled)
        assertFalse(view.visibleBounds.isEmpty)
        if (klass == BUTTON || id == null || id == "android:id/text1") {
            assertTrue("Expected a direct click target: $text", view.isClickable)
        }
        Log.i("EquateContract", "VERIFIED $klass | ${view.resourceName ?: "(label)"} | $text")
        return view
    }

    private fun capture(name: String) {
        if (!collectEvidence) return
        val dir = File(app.getExternalFilesDir(null), "equate-evidence").apply { mkdirs() }
        device.waitForIdle(1000)
        device.dumpWindowHierarchy(File(dir, "$name.xml"))
        assertTrue(device.takeScreenshot(File(dir, "$name.png")))
    }

    companion object {
        private const val PACKAGE = "com.llamacorp.equate"
        private const val BUTTON = "android.widget.Button"
        private const val TEXT = "android.widget.TextView"
        private const val WAIT = 6000L
    }
}
