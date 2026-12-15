package com.llamacorp.equate.core

import java.math.BigDecimal

/** Parse common Chinese numerals without passing values through a binary floating type. */
internal object SpokenNumbers {
    private const val digits = "零一二三四五六七八九"
    private val factors = mapOf('十' to 10L, '百' to 100L, '千' to 1_000L, '万' to 10_000L, '亿' to 100_000_000L)
    private val numeral = Regex("[〇零一二两三四五六七八九十百千万亿点]+")
    private val withMagnitude = Regex("""(\d+(?:[.]\d+)?)([万亿])""")

    fun expand(text: String): String {
        if (text.none { it in digits || it in factors || it in "〇两点半负" }) return text
        val expanded = withMagnitude.replace(text) {
            val scaled = it.groupValues[1].toBigDecimal().multiply(factors.getValue(it.groupValues[2].single()).toBigDecimal())
            scaled.stripTrailingZeros().toPlainString()
        }.replace("负", "-")
        return numeral.replace(expanded) { match ->
            val value = match.value
            val start = match.range.first
            val previous = expanded.getOrNull(start - 1)
            val following = expanded.getOrNull(match.range.last + 1)
            val suffix = expanded.substring(start)
            when {
                suffix.startsWith("千克") || suffix.startsWith("千米") || suffix.startsWith("千瓦") ||
                    suffix.startsWith("千帕") || suffix.startsWith("千卡") || suffix.startsWith("千焦") ||
                    suffix.startsWith("千赫") || suffix.startsWith("千比特") || suffix.startsWith("百公里") -> value
                value == "两" && previous?.isDigit() == true -> value
                value.endsWith("两") && value.length > 1 -> number(value.dropLast(1)) + "两"
                // A numeral abutting a unit beginning with 千, e.g. 五千克 or 一千米.
                value.endsWith("千") && following in listOf('克','米','瓦','帕','卡','焦','赫') && value.length > 1 ->
                    number(value.dropLast(1)) + "千"
                value == "点" && previous?.isDigit() == true && following?.isDigit() == true -> "."
                else -> number(value)
            }
        }
    }

    private fun number(raw: String): String {
        val parts = raw.replace('〇','零').replace('两','二').split('点')
        require(parts.size <= 2 && parts[0].isNotEmpty())
        val integral = parts[0]
        val whole = if (integral.none { it in factors }) {
            integral.map { digits.indexOf(it) }.joinToString("")
        } else {
            var total = BigDecimal.ZERO
            var section = 0L
            var pending = 0
            var last = 10_000L
            var group = Long.MAX_VALUE
            for (symbol in integral) {
                val digit = digits.indexOf(symbol)
                if (digit >= 0) {
                    require(pending == 0)
                    pending = digit
                    continue
                }
                val multiplier = factors.getValue(symbol)
                if (multiplier >= 10_000) {
                    require(group > multiplier && section + pending > 0)
                    total = total.add((section + pending).toBigDecimal().multiply(multiplier.toBigDecimal()))
                    section = 0
                    group = multiplier
                    last = 10_000L
                } else {
                    require(multiplier < last)
                    section += (if (pending == 0) 1L else pending.toLong()) * multiplier
                    last = multiplier
                }
                pending = 0
            }
            total.add((section + pending).toBigDecimal()).toPlainString()
        }
        if (parts.size == 1) return whole
        require(parts[1].isNotEmpty() && parts[1].all { it in digits })
        return whole + "." + parts[1].map { digits.indexOf(it) }.joinToString("")
    }
}
