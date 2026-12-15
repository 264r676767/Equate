package com.llamacorp.equate.core

import java.math.BigDecimal

data class Preview(
    val source: BigDecimal? = null,
    val result: BigDecimal? = null,
    val problem: Problem? = null
)

/** Shared between the Android screen, history recall and JVM interaction tests. */
data class Draft(
    val category: Category = Category.CURRENCY,
    val selection: Selection = category.initial,
    val expression: String = "",
    val solved: Boolean = false
) {
    val input: String get() = expression.ifEmpty { "1" }

    fun preview(book: RateBook?): Preview {
        var amount: BigDecimal? = null
        return try {
            amount = Expression.evaluate(input, preview = true)
            Preview(amount, Conversion.convert(amount, category, selection, book))
        } catch (failure: CalculationError) {
            Preview(source = amount, problem = failure.kind)
        }
    }

    fun key(key: String): Draft = when (key) {
        Keypad.CLEAR -> copy(expression = "0", solved = true)
        Keypad.EQUALS -> copy(expression = DecimalMath.exact(Keypad.finish(input)), solved = true)
        Keypad.BACK -> copy(expression = expression.dropLast(1).ifEmpty { "0" }, solved = false)
        else -> {
            val start = when {
                // A smart result can retain the original expression for history. A continuation
                // operates on the displayed total, even when the new operator has higher precedence.
                solved && key in listOf("+", "−", "-", "×", "*", "÷", "/", "%") ->
                    DecimalMath.exact(Keypad.finish(input))
                expression.isEmpty() && key in listOf("+", "×", "÷", "%") -> input
                else -> expression
            }
            copy(expression = Keypad.type(start, key, solved), solved = false)
        }
    }

    fun swap(book: RateBook?): Draft {
        val value = preview(book).result ?: return copy(selection = selection.swap())
        return copy(selection = selection.swap(), expression = DecimalMath.exact(value), solved = true)
    }

    fun chooseYear(year: Int, basis: Basis = Basis.PURCHASING_POWER): Draft =
        copy(selection = selection.chooseYear(year, basis))

    fun shortcut(index: Int): Draft {
        val symbol = shortcuts()[index] ?: return this
        return copy(selection = selection.shortcut(symbol))
    }

    /** A null entry reserves the fixed sixth historical USD slot. */
    fun shortcuts(): List<String?> {
        val keys = category.units.take(9).mapTo(mutableListOf<String?>()) { it.symbol }
        if (category == Category.CURRENCY) {
            keys.removeAt(8)
            keys.add(5, null)
        }
        // Never displace an automation-critical position when promoting an extended unit.
        val pinned = when (category) {
            Category.CURRENCY -> setOf(0, 2, 5, 8)
            Category.AREA -> setOf(0, 3)
            else -> emptySet()
        }
        val active = listOf(selection.from, selection.to).filterNot { it == Selection.PAST }
        for (symbol in active) {
            if (symbol !in keys) {
                val index = keys.indices.last { it !in pinned && keys[it] !in active }
                keys[index] = symbol
            }
        }
        return keys
    }
}
