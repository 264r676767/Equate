package com.llamacorp.equate.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ExpressionTest {
    private fun equal(expected: String, text: String, preview: Boolean = false) {
        assertEquals(text, 0, Expression.evaluate(text, preview).compareTo(BigDecimal(expected)))
    }

    private fun fails(kind: Problem, input: String) {
        assertEquals(input, kind, assertThrows(CalculationError::class.java) { Expression.evaluate(input) }.kind)
    }

    @Test fun decimalArithmeticIsExact() {
        equal("0.3", "0.1 + 0.2")
        equal("0", "0.1 + 0.2 − 0.3")
        equal("0.07", ".1×.7")
        equal("-0.125", "1/-8")
    }

    @Test fun precedenceSignsAndParentheses() {
        equal("20", "10 + 5 * 2")
        equal("30", "(10+5)×2")
        equal("14", "2(3+4)")
        equal("24", "(1+2)(2×4)")
        equal("10", "−(−4−6)")
        equal("1", "8÷4÷2")
        equal("-6", "2×−3")
        equal("0.2", "2e-6 × 1E5")
    }

    @Test fun percentageUsesCalculatorSemantics() {
        equal("0.125", "12.5%")
        equal("220", "200+10%")
        equal("180", "200−10%")
        equal("20", "200×10%")
        equal("2", "200÷10000%")
        equal("242", "200+10%+10%")
    }

    @Test fun partialTextAndSmartParentheses() {
        equal("10", "10+", true)
        equal("15", "3×(2+3", true)
        assertEquals(0, BigDecimal("15").compareTo(Keypad.finish("3×(2+3")))
        fails(Problem.INCOMPLETE, "(")
        fails(Problem.INCOMPLETE, "3+")
        fails(Problem.INCOMPLETE, "2×(3")
        fails(Problem.SYNTAX, "1.2.3")
        fails(Problem.SYNTAX, "1)")
        fails(Problem.SYNTAX, "x")
        fails(Problem.SYNTAX, "1%%")
    }

    @Test fun zeroExtremeAndResourceBounds() {
        fails(Problem.DIVISION_BY_ZERO, "1÷(2−2)")
        fails(Problem.DIVISION_BY_ZERO, "1/0.000")
        fails(Problem.RANGE, "9e999×10")
        fails(Problem.RANGE, "1e-999/10")
        fails(Problem.RANGE, "2e999999999")
        fails(Problem.TOO_LONG, "2".repeat(129))
        fails(Problem.TOO_LONG, "(".repeat(40) + "1" + ")".repeat(40))
        fails(Problem.TOO_LONG, "1+".repeat(300) + "1")
    }

    @Test fun fiftyDigitsAndVeryLargeAndSmallDisplays() {
        val value = "1234567890".repeat(5)
        equal(value, value)
        equal("1" + "0".repeat(50), "9".repeat(50) + "+1")
        assertEquals("1.23456789012e49", DecimalMath.display(BigDecimal(value)))
        assertEquals("1e-9", DecimalMath.display(BigDecimal("0.000000001")))
        assertEquals("10", DecimalMath.exact(BigDecimal.TEN))
        for (n in listOf("9e999", "4e-999", "5.40", value)) {
            equal(n, DecimalMath.exact(BigDecimal(n)))
        }
    }

    @Test fun keyboardNeverSwallowsRepeatedDigits() {
        fun type(keys: String) = keys.fold(Draft()) { draft, ch -> draft.key(ch.toString()) }
        assertEquals("10000", type("10000").input)
        assertEquals("20", type("10+5×2=").input)
        assertEquals("40", type("10+5×2=×2=").input)
        assertEquals("7", type("10+5×2=7").input)
        assertEquals("2×3", type("2++÷××3").input)
        assertEquals("0.01", type("0..0.1").input)
        assertEquals("−6", type("−6").input)
        assertEquals("0", type("123").key(Keypad.CLEAR).input)
        assertEquals("0", type("1").key(Keypad.BACK).input)
        assertEquals("15", type("3(2+3)=").input)
        assertEquals("9".repeat(50), type("9".repeat(50)).input)
    }

    @Test fun fullPrecisionResultsRemainEditable() {
        val long = "12345678".repeat(16)
        equal(long, "$long÷1")
        val third = Draft(Category.AREA, expression = "1÷3").key("=")
        assertEquals(128, Expression.evaluate(third.input).precision())
        assertEquals("0.333333333333", DecimalMath.display(third.preview(null).source!!))
        assertEquals("1", DecimalMath.display(third.key("×").key("3").key("=").preview(null).source!!))
        for (exponent in listOf(-999, -25, -1, 0, 120, 999)) {
            val value = BigDecimal(long).scaleByPowerOfTen(exponent - 127)
            equal(value.toString(), DecimalMath.exact(value))
        }
    }

    @Test fun deterministicKeyStressProducesOnlyTypedErrors() {
        val random = kotlin.random.Random(473)
        val tokens = "0123456789+−×÷().%=".map { it.toString() } + listOf(Keypad.BACK, Keypad.CLEAR)
        var d = Draft(Category.AREA)
        repeat(6000) {
            d = try { d.key(tokens.random(random)) } catch (_: CalculationError) { d }
            val result = d.preview(null)
            assertTrue(result.result != null || result.problem != null)
        }
    }
}
