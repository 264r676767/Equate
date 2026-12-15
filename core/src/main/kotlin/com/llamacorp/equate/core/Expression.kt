package com.llamacorp.equate.core

import java.math.BigDecimal

/** Small, bounded arithmetic grammar. Only parenthesized sums recurse. */
object Expression {
    internal const val MAX_NESTING = 36

    fun evaluate(text: String, preview: Boolean = false): BigDecimal {
        if (text.length > DecimalMath.MAX_LENGTH) throw CalculationError(Problem.TOO_LONG)
        val input = text.filterNot { it.isWhitespace() }.replace('×', '*')
            .replace('÷', '/').replace('−', '-')
        val trimmed = if (preview) input.trimEnd('+', '-', '*', '/') else input
        if (trimmed.isEmpty()) throw CalculationError(Problem.INCOMPLETE)
        return try {
            Parser(trimmed, preview).parse()
        } catch (_: ArithmeticException) {
            throw CalculationError(Problem.RANGE)
        } catch (_: NumberFormatException) {
            throw CalculationError(Problem.SYNTAX)
        }
    }

    private class Parser(private val input: String, private val preview: Boolean) {
        private var i = 0
        private val next get() = input.getOrNull(i)
        private fun take(token: Char): Boolean {
            if (next != token) return false
            i++
            return true
        }

        fun parse(): BigDecimal {
            val result = sum(0)
            if (i != input.length) throw CalculationError(Problem.SYNTAX)
            return DecimalMath.checked(result)
        }

        private fun sum(depth: Int): BigDecimal {
            if (depth > MAX_NESTING) throw CalculationError(Problem.TOO_LONG)
            var result = product(depth).value
            while (next == '+' || next == '-') {
                val subtract = input[i++] == '-'
                val right = product(depth)
                // A standalone percentage in an addition is relative to the running total.
                val delta = if (right.percent) result.multiply(right.value) else right.value
                result = bounded(if (subtract) result.subtract(delta) else result.add(delta))
            }
            return result
        }

        private data class Factor(val value: BigDecimal, val percent: Boolean)

        private fun product(depth: Int): Factor {
            var term = factor(depth)
            while (next == '*' || next == '/' || next == '(') {
                val divide = take('/')
                if (!divide) take('*') // A following parenthesis implies multiplication.
                val right = factor(depth).value
                val result = if (divide) DecimalMath.divide(term.value, right)
                    else term.value.multiply(right)
                term = Factor(bounded(result), false)
            }
            return term
        }

        private fun factor(depth: Int): Factor {
            var negative = false
            while (next == '+' || next == '-') if (input[i++] == '-') negative = !negative
            var value = if (take('(')) {
                val inner = sum(depth + 1)
                if (!take(')') && !(preview && next == null)) invalid()
                inner
            } else literal()
            if (negative) value = value.negate()
            val percent = take('%')
            if (percent) value = value.movePointLeft(2)
            return Factor(bounded(value), percent)
        }

        private fun literal(): BigDecimal {
            val start = i
            var digits = takeDigits()
            if (take('.')) digits += takeDigits()
            if (digits == 0) invalid()
            if (digits > DecimalMath.MAX_DIGITS) throw CalculationError(Problem.TOO_LONG)
            if (take('E') || take('e')) {
                if (!take('-')) take('+')
                val length = takeDigits()
                if (length == 0) invalid()
                if (length > 3) throw CalculationError(Problem.RANGE)
            }
            return BigDecimal(input.substring(start, i))
        }

        private fun takeDigits(): Int {
            val start = i
            while (i < input.length && input[i] in '0'..'9') i++
            return i - start
        }

        private fun invalid(): Nothing =
            throw CalculationError(if (next == null) Problem.INCOMPLETE else Problem.SYNTAX)

        private fun bounded(number: BigDecimal) = DecimalMath.checked(number)
    }
}

/** Pure keypad editing. Repeated digits and deliberate double taps must never be debounced. */
object Keypad {
    const val CLEAR = "AC"
    const val BACK = "⌫"
    const val EQUALS = "="
    private const val operators = "+−×÷"
    private val trailingNumber = Regex("""[0-9.]+$""")

    fun type(previous: String, token: String, justEvaluated: Boolean = false): String {
        if (token == CLEAR) return ""
        if (token == BACK) return previous.dropLast(1)
        if (token.length != 1) return previous
        val key = when (val ch = token.first()) {
            '*' -> '×'
            '/' -> '÷'
            '-' -> '−'
            else -> ch
        }
        val original = if (justEvaluated && (key.isDigit() || key == '.' || key == '(')) "" else previous
        val last = original.lastOrNull()
        val operand = last != null && (last.isDigit() || last == ')' || last == '%' || last == '.')
        val afterGroup = last == ')' || last == '%'
        val number = trailingNumber.find(original)?.value.orEmpty()
        val updated = when {
            key in '0'..'9' -> when {
                afterGroup -> "$original×$key"
                number == "0" -> original.dropLast(1) + key
                number.count(Char::isDigit) >= DecimalMath.MAX_DIGITS -> throw CalculationError(Problem.TOO_LONG)
                else -> original + key
            }
            key == '.' -> when {
                afterGroup -> "$original×0."
                '.' in number -> original
                number.isEmpty() -> original + "0."
                else -> original + '.'
            }
            key == '(' -> if (operand) original + "×(" else original + "("
            key == ')' && operand && balance(original) > 0 -> original + ')'
            key == '%' && operand && last != '%' -> original + '%'
            key in operators -> when {
                last == null || last == '(' -> if (key == '−') original + key else original
                operand -> original + key
                key == '−' && (last == '×' || last == '÷') -> original + key
                else -> {
                    val prefix = original.trimEnd { it in operators }
                    if (prefix.isEmpty() || prefix.endsWith('(')) original else prefix + key
                }
            }
            else -> original
        }
        if (updated.length > DecimalMath.MAX_LENGTH) throw CalculationError(Problem.TOO_LONG)
        return updated
    }

    fun finish(input: String): BigDecimal {
        val missing = balance(input)
        if (missing > Expression.MAX_NESTING) throw CalculationError(Problem.TOO_LONG)
        if (missing < 0) throw CalculationError(Problem.SYNTAX)
        return Expression.evaluate(input + ")".repeat(missing))
    }

    private fun balance(text: String) = text.count { it == '(' } - text.count { it == ')' }
}
