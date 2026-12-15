package com.llamacorp.equate.core

import java.math.BigDecimal

enum class SmartIssue { UNKNOWN, MISMATCH, AMBIGUOUS, SAME_UNIT, INVALID_YEAR, YEAR_REQUIRES_USD, LIMIT }
internal class SmartFailure(val issue: SmartIssue) : IllegalArgumentException(issue.name)
internal fun fail(issue: SmartIssue): Nothing = throw SmartFailure(issue)

internal data class SmartRequest(
    val category: Category,
    val source: String,
    val expression: String,
    val target: String? = null,
    val year: Int = 1975,
    val basis: Basis = Basis.CURRENT,
    val mixed: Boolean = false
)

internal object SmartParser {
    const val MAX_QUERY = 256
    private const val MAX_TERMS = 12
    private val optionalIntro = Regex("""^(?:(?:请问|请|帮我|麻烦|把|将|计算|换算一下|换算|convert\s+|what(?:'s| is)\s+|how much is\s+)\s*)+""", RegexOption.IGNORE_CASE)
    private val reversed = Regex("""^how (?:many|much) (.+?) (?:are there in|are in|in|is) (.+)$""", RegexOption.IGNORE_CASE)
    private val connector = Regex(
        """(?:可以兑换|可以换|能兑换|能换|换算成|转换成|换算为|折合成|相当于|折合|转换为|换算|换成|转成|转为|兑换|等于|等值|兑|换|转(?!每分)|是|->|=>|→|➜|=|≈|\binto\b|\bto\b)\s*(?:现在|今天)?(?:的)?\s*(?:多少|几)?|有多少|多少""",
        RegexOption.IGNORE_CASE)
    private val destination = Regex("""\s+(?:a|en|à|em|para|nach|zu|auf)\s+""", RegexOption.IGNORE_CASE)
    private val jpConversion = Regex("""^(.+?)(?:を|から)(.+?)(?:に|へ)(?:変换|换算|する|変换する|换算する)?$""")
    private val krConversion = Regex("""^(.+?)(?:을|를|에서)\s*(.+?)(?:으로|로)(?:\s*변환)?$""")
    private val inWord = Regex("""(?<=\s)in(?=\s)""", RegexOption.IGNORE_CASE)
    private val annual = Regex("""年均汇率|年平均汇率|历史汇率|当年汇率|年均|annual(?:\s+(?:average|rate))?|historical rate""", RegexOption.IGNORE_CASE)
    private val usdYear = Regex("""(?:USD|美元|美金)\s*/?\s*(?:\[|\()\s*(\d{4})\s*(?:\]|\))""", RegexOption.IGNORE_CASE)
    private val yearPrefix = Regex("""(?<![\d.])(\d{4})\s*年(?!份数)(?:的)?""")
    private val yearEnglish = Regex("""\b(?:in|from)\s+(\d{4})\s*$""", RegexOption.IGNORE_CASE)
    private val usdWord = Regex("""usd|美元|美金|美刀|us\s*dollars?|[$]""", RegexOption.IGNORE_CASE)
    private val chineseHeight = Regex("""^(\d{1,2})米(\d{1,2})$""")
    private val chineseHalf = Regex("""(\d+)(小时|个小时|米|公斤|斤|天|分钟|秒)半""")
    private val white = Regex("""\s+""")
    private val mathWord = Regex("""乘以|除以|加上|减去|乘|除|减|加(?!元|币|拿大)""")
    private val thousands = Regex("""(?<![\d.,])([1-9]\d{0,2}(?:,\d{3})+)(?![\d,])""")
    private val europeanGroups = Regex("""(?<![\d.,])([1-9]\d{0,2}(?:[. ]\d{3})+)(?=,\d)""")
    private val comma = Regex("""(?<=\d),(?=\d)""")
    private val spokenFraction = Regex("""(\d+)分之(\d+)""")
    private val mixedFraction = Regex("""(?<![\d.])(\d+)(?:\s+|又)(\d+)\s*/\s*(\d+)(?![\d.])""")
    private val betweenNumbers = Regex("""\d\s+\d""")

    fun parse(raw: String, context: Draft, language: AppLanguage? = null): SmartRequest {
        if (raw.length > MAX_QUERY) fail(SmartIssue.LIMIT)
        val normalized = SmartLexicon.normalize(raw).trim()
        var text = if (normalized.lastOrNull() in listOf('?', '!', '。')) normalized.dropLast(1).trimEnd()
            else normalized
        text = text.replace(optionalIntro, "").replace("个小时", "小时")
            .replace("块人民币", "人民币").replace("人民币元", "人民币").replace("元人民币", "人民币")
            .replace("个半小时", "小时半").replace("多少个", "多少")
        reversed.matchEntire(text)?.let { text = it.groupValues[2] + " → " + it.groupValues[1] }
        for (pattern in listOf(jpConversion, krConversion)) {
            pattern.matchEntire(text)?.let { text = it.groupValues[1] + " → " + it.groupValues[2] }
        }
        text = SpokenNumbers.expand(text)
        val yearly = annual.containsMatchIn(text)
        text = text.replace(annual, "").trim()
        var vintage: Int? = null
        fun year(match: MatchResult) {
            if (vintage != null) fail(SmartIssue.INVALID_YEAR)
            vintage = match.groupValues[1].toInt()
        }
        text = usdYear.replace(text) { year(it); "USD" }
        if (usdWord.containsMatchIn(text)) {
            text = yearPrefix.replace(text) { year(it); "" }
            text = yearEnglish.replace(text) { year(it); "" }
        }
        if (yearly && vintage == null) fail(SmartIssue.INVALID_YEAR)
        val year = vintage ?: 1975
        if (year !in (if (yearly) 1960 else 1913)..2025) fail(SmartIssue.INVALID_YEAR)
        text = text.replace("人民币", "CNY").replace("加拿大元", "CAD")
        val marker = connector.find(text) ?: destination.findAll(text).lastOrNull {
            // A preposition inside the unit name is not a destination ("cuillères à café").
            findUnits(text.drop(it.range.last + 1)).isNotEmpty()
        } ?: inWord.findAll(text).lastOrNull()
        var left = (marker?.let { text.take(it.range.first) } ?: text).trim()
        val right = marker?.let { text.drop(it.range.last + 1).trim() }
        if (right.isNullOrBlank() && marker != null) fail(SmartIssue.UNKNOWN)
        val targets = right?.let { findUnits(it) }
        if (targets != null && targets.isEmpty()) fail(SmartIssue.UNKNOWN)
        left = spokenFraction.replace(left) { it.groupValues[2] + "/" + it.groupValues[1] }
        left = mixedFraction.replace(left) {
            val (whole, numerator, denominator) = it.destructured
            if (denominator.toBigDecimal().signum() == 0) throw CalculationError(Problem.DIVISION_BY_ZERO)
            if (numerator.toBigDecimal() >= denominator.toBigDecimal()) fail(SmartIssue.UNKNOWN)
            "($whole+$numerator/$denominator)"
        }
        val decimalComma = language in listOf(AppLanguage.ES, AppLanguage.FR, AppLanguage.DE, AppLanguage.PT)
        if (decimalComma) left = europeanGroups.replace(left) { it.value.replace(".", "").replace(" ", "") }
        if (betweenNumbers.containsMatchIn(left)) fail(SmartIssue.UNKNOWN)
        left = left.replace(mathWord) {
            when (it.value.first()) {
                '加' -> "+"
                '减' -> "-"
                '乘' -> "×"
                else -> "÷"
            }
        }
        if (!decimalComma) {
            left = thousands.replace(left) { it.value.replace(",", "") }
        }
        left = left.replace(comma, ".")
        left = chineseHalf.replace(left) { it.groupValues[1] + ".5" + it.groupValues[2] }
        left = chineseHeight.replace(left) { it.groupValues[1] + "." + it.groupValues[2] + "米" }
        left = left.replace(white, "")
        if (left.startsWith("半")) left = "0.5" + left.drop(1)
        if (left.isEmpty()) fail(SmartIssue.UNKNOWN)
        val pieces = pieces(left)
        if (pieces.isEmpty()) {
            if (targets != null || vintage != null) fail(SmartIssue.UNKNOWN)
            val expression = arithmetic(left)
            Expression.evaluate(expression)
            val pair = context.selection
            return SmartRequest(context.category, pair.from, expression, pair.to, pair.year, pair.basis)
        }
        val candidates = pieces.map { it.units.map(UnitRef::category).toSet() }
        val categories = candidates.reduce { a, b -> a intersect b }.filter { category ->
            targets == null || targets.any { it.category == category }
        }
        if (categories.isEmpty()) fail(SmartIssue.MISMATCH)
        val category = when {
            categories.size == 1 -> categories.single()
            partsAreFeetAndInches(left, categories) -> Category.LENGTH
            categories.all { it == Category.COOKING || it == Category.VOLUME } -> Category.VOLUME
            else -> fail(SmartIssue.AMBIGUOUS)
        }
        fun code(options: List<UnitRef>): String {
            val refs = options.filter { it.category == category }
            if (refs.size != 1) fail(SmartIssue.AMBIGUOUS)
            return refs.single().symbol
        }
        val target = targets?.let(::code)
        val terms = pieces.map { it.expression to code(it.units) }
        // Use the finest component to keep common mixed measures exact (5 ft 8 in = 68 in).
        val base = terms.map { it.second }.filter { it != target }.minWithOrNull { leftUnit, rightUnit ->
            val a = category.unit(leftUnit)
            val b = category.unit(rightUnit)
            a.numerator.multiply(b.denominator).compareTo(b.numerator.multiply(a.denominator))
        } ?: terms.first().second
        if (vintage != null && (base != "USD" || terms.size != 1)) fail(SmartIssue.YEAR_REQUIRES_USD)
        if (base == target && vintage == null) fail(SmartIssue.SAME_UNIT)
        if (terms.size > 1 && category in setOf(Category.CURRENCY, Category.TEMPERATURE, Category.FUEL)) {
            fail(SmartIssue.MISMATCH)
        }
        val expression = if (terms.size == 1) {
            terms.first().first.also { Expression.evaluate(it) }
        } else {
            var sum = BigDecimal.ZERO
            terms.forEach { (expr, unit) ->
                val amount = Expression.evaluate(expr)
                val adjusted = if (unit == base) amount else Conversion.convert(amount, category, Selection(unit, base))
                sum = sum.add(adjusted)
            }
            DecimalMath.exact(DecimalMath.checked(sum))
        }
        val basis = when {
            vintage == null -> Basis.CURRENT
            yearly -> Basis.ANNUAL_RATE
            else -> Basis.PURCHASING_POWER
        }
        return SmartRequest(category, if (vintage == null) base else Selection.PAST, expression,
            target, year, basis, terms.size > 1)
    }

    private fun partsAreFeetAndInches(left: String, categories: List<Category>) =
        Category.LENGTH in categories && '\'' in left && '"' in left

    private data class Piece(val expression: String, val units: List<UnitRef>)

    private fun findUnits(token: String) = SmartLexicon.lookup(token)

    private fun numericStart(c: Char?) = c != null && (c.isDigit() || c in "+-(.")
    private fun arithmetic(value: String) = value.replace('*', '×').replace('/', '÷').replace('-', '−')

    /** Scan numbers separately so the E in EUR and the 2 in m² cannot become parts of an exponent. */
    private fun expressionEnd(text: String): Int {
        var i = 0
        while (i < text.length) {
            val next = text.getOrNull(i + 1)
            when (text[i]) {
                in '0'..'9', '+', '-', '×', '÷', '*', '(', ')', '.', '%' -> i++
                '/' -> if (numericStart(next)) i++ else break
                'e', 'E' -> {
                    val offset = if (next == '-' || next == '+') 2 else 1
                    if (i == 0 || text.getOrNull(i + offset)?.isDigit() != true) break
                    i += offset
                }
                else -> break
            }
        }
        return i
    }

    private fun pieces(input: String): List<Piece> {
        val parts = mutableListOf<Piece>()
        var rest = input
        // Codes and currency signs are also accepted as prefixes, e.g. USD 12 or $9.99.
        if (!numericStart(rest.firstOrNull())) {
            val token = SmartLexicon.leading(rest) { it.isEmpty() || numericStart(it.firstOrNull()) }
                ?: fail(SmartIssue.UNKNOWN)
            val amount = rest.drop(token.length).ifEmpty { "1" }
            if (expressionEnd(amount) != amount.length) fail(SmartIssue.UNKNOWN)
            return listOf(Piece(arithmetic(amount), token.candidates))
        }
        while (rest.isNotEmpty()) {
            if (parts.size == MAX_TERMS) fail(SmartIssue.LIMIT)
            val n = expressionEnd(rest)
            if (n == 0) fail(SmartIssue.UNKNOWN)
            val expression = arithmetic(rest.take(n))
            rest = rest.drop(n)
            if (rest.isEmpty()) {
                if (parts.isEmpty()) return emptyList()
                fail(SmartIssue.UNKNOWN)
            }
            val token = SmartLexicon.leading(rest) { it.isEmpty() || numericStart(it.firstOrNull()) }
                ?: fail(SmartIssue.UNKNOWN)
            val refs = if (token.candidates.any { it.symbol == "m" } &&
                parts.any { part -> part.units.any { it.category == Category.TIME } }) {
                listOf(UnitRef(Category.TIME, "min"))
            } else token.candidates
            parts += Piece(expression, refs)
            rest = rest.drop(token.length)
        }
        return parts
    }
}
