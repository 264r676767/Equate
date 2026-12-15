package com.llamacorp.equate.core

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class SmartConverterTest {
    private val book by lazy {
        RateBook.read { name ->
            checkNotNull(javaClass.getResourceAsStream("/$name")).bufferedReader().use { it.readText() }
        }
    }

    private fun answer(text: String, context: Draft = Draft(), recent: List<Draft> = emptyList()) =
        SmartConverter.resolve(text, context, book, recent)
    private fun top(text: String, context: Draft = Draft(), recent: List<Draft> = emptyList()): SmartOffer {
        val response = answer(text, context, recent)
        return checkNotNull(response.offers.firstOrNull()) { "$text → $response" }
    }
    private fun checkValue(text: String, expected: String, to: String) {
        val offer = top(text)
        assertEquals(text, to, offer.draft.selection.to)
        assertEquals("$text → ${offer.result}", 0, expected.toBigDecimal().compareTo(offer.result))
        assertEquals(offer.result, offer.draft.preview(book).result)
    }

    @Test fun mixedUnitsCombineAndRoundTrip() {
        for (input in listOf("5'8\" to cm", "5′8″是多少厘米？", "5 ft 8 in to cm",
            "五英尺八英寸转厘米", "How many centimetres are in 5 feet 8 inches?",
            "请帮我把5英尺8英寸换算成厘米", "5 feet 8 inches in centimetres")) {
            checkValue(input, "172.72", "cm")
            assertTrue(answer(input).mixed)
        }
        checkValue("1米75 转 厘米", "175", "cm")
        checkValue("1m20cm to mm", "1200", "mm")
        checkValue("2km+300m to m", "2300", "m")
        checkValue("2公里减去300米换米", "1700", "m")
        checkValue("1米30厘米转米", "1.3", "m")
        checkValue("2lb 8oz -> gr", "17500", "gr")
        checkValue("一斤二两换克", "600", "g")
    }

    @Test fun durationsAndChineseWords() {
        listOf("1h30m to s", "1小时30分转秒", "一个半小时是多少秒", "1小时半换成秒",
            "一小时三十分钟等于多少秒", "1 h 30 min → seconds").forEach { checkValue(it, "5400", "s") }
        checkValue("半小时是多少分钟", "30", "min")
        checkValue("三点五公斤是多少斤", "7", "斤")
        checkValue("两千克换成克", "2000", "g")
        checkValue("一万二千三百四十五米换成公里", "12.345", "km")
        checkValue("1.25万米换公里", "12.5", "km")
        checkValue("两百毫升等于多少升", "0.2", "L")
    }

    @Test fun caseSensitiveBitsBytesFrequencyAndEnergy() {
        checkValue("10 MB to B", "10000000", "B")
        checkValue("10 Mb to B", "1250000", "B")
        checkValue("8b to B", "1", "B")
        checkValue("1MiB -> KiB", "1024", "KiB")
        checkValue("2MW转W", "2000000", "W")
        checkValue("2mW转W", "0.002", "W")
        checkValue("1MHz to Hz", "1000000", "Hz")
        checkValue("1mHz to Hz", "0.001", "Hz")
        checkValue("2度电换焦耳", "7200000", "J")
    }

    @Test fun arithmeticScientificNotationAndUnitNormalization() {
        listOf("10+5*2 in² to acre", "（10＋5×2）平方英寸换算成英亩", "20 sq in to acres",
            "20in^2换ACRE").forEach {
            assertEquals(it, "3.18845015815e-6", DecimalMath.display(top(it).result))
        }
        checkValue("0.1+0.2 kg to g", "300", "g")
        checkValue("10+20% kg to g", "12000", "g")
        checkValue("1e-9m转纳米", "1", "nm")
        checkValue("120 km/h to m/s", "33." + "3".repeat(126), "m/s")
        checkValue("32 ℉ = ℃", "0", "°C")
        checkValue("负四十摄氏度转华氏度", "-40", "°F")
        checkValue("0,5 kg to g", "500", "g")
        checkValue("1,234,567.89cm to m", "12345.6789", "m")
        checkValue("3英寸换纳米", "76200000", "nm")
        checkValue("1 grain to g", "0.06479891", "g")
        checkValue("1 ft in inches", "12", "in")
        checkValue("1㎡等于多少平方厘米", "10000", "CM²")
        assertEquals("10+5×2", top("10+5*2kg → lb").draft.input)
    }

    @Test fun historicUsdRatesAreExplicitAndSeparate() {
        for (q in listOf("1975年1美元换港币", "一九七五年的一美元等于多少港元",
            "USD/[1975] → HKD", "1 USD (1975) to HKD", "1 USD to HKD in 1975")) {
            val result = top(q)
            assertEquals(q, Selection(Selection.PAST, "HKD", 1975, Basis.PURCHASING_POWER), result.draft.selection)
            assertEquals(q, "46.872085964", DecimalMath.display(result.result))
        }
        checkValue("1975年年均汇率 1美元兑加元", "1.01715926333333", "CAD")
        checkValue("1 USD (1975) to HKD annual rate", "4.93516666658333", "HKD")
        assertEquals(Problem.RATE_UNAVAILABLE, answer("1975年1美元兑欧元 当年汇率").problem)
        assertEquals(SmartIssue.INVALID_YEAR, answer("1900年1美元换港元").issue)
        assertEquals(SmartIssue.INVALID_YEAR, answer("2027年1美元换港元").issue)
        assertEquals(SmartIssue.INVALID_YEAR, answer("美元兑欧元 年均汇率").issue)
    }

    @Test fun currencyAliasesAndPrefixes() {
        val expected = top("100 USD to CNY").result
        for (q in listOf("$100 to RMB", "USD 100 to CNY", "一百美元是多少人民币", "100美金兑换人民币",
            "convert 100 dollars into Chinese yuan", "100美刀转元")) {
            assertEquals(q, expected, top(q).result)
        }
        assertEquals("CAD", top("20加元换美元").draft.selection.from)
        assertEquals("EUR", top("1EUR换USD").draft.selection.from)
        assertEquals(SmartIssue.AMBIGUOUS, answer("¥100 to USD").issue)
        assertEquals(Problem.RATE_UNAVAILABLE, SmartConverter.resolve("$10 to HKD", Draft(), null).problem)
        assertNotNull(SmartConverter.resolve("10 ft", Draft(), null).offers.firstOrNull())
    }

    @Test fun targetsWinOverRecencyAndPreferredScale() {
        val last = Draft(Category.LENGTH, Selection("m", "yd"))
        val older = Draft(Category.LENGTH, Selection("m", "ft"))
        val history = listOf(Draft(Category.WEIGHT), last, older)
        val response = answer("1500m", recent = history)
        assertEquals(4, response.offers.size)
        assertEquals(listOf("yd", "km"), response.offers.take(2).map { it.draft.selection.to })
        assertEquals(Suggestion.RECENT, response.offers.first().reason)
        val explicit = answer("1500 m to cm", recent = history).offers
        assertEquals(listOf("cm", "yd", "km"), explicit.take(3).map { it.draft.selection.to })
        assertEquals(Suggestion.REQUESTED, explicit.first().reason)
        assertEquals(4, explicit.map { it.draft.selection.to }.distinct().size)
        listOf("1500 m" to "km", "0.005 kg" to "g", "3600 s" to "h", "1024 MiB" to "GiB",
            "1250000 W" to "MW").forEach { (input, target) ->
            val suggestion = top(input)
            assertEquals(input, target, suggestion.draft.selection.to)
            assertEquals(Suggestion.SCALE, suggestion.reason)
        }
    }

    @Test fun continuationsUseDisplayedTotalButHistoryRetainsFormula() {
        val original = top("10+5×2kg to g").draft
        assertEquals("10+5×2", original.input)
        assertTrue(original.solved)
        assertEquals("20×2", original.key("×").key("2").input)
        assertEquals("40000", DecimalMath.exact(original.key("×").key("2").preview(book).result!!))
        assertEquals("9", original.key("9").input)
        assertEquals("0.2", DecimalMath.exact(original.key("%").preview(book).source!!))
    }

    @Test fun bareArithmeticUsesCurrentPairEvenInReverse() {
        val context = Draft(Category.LENGTH, Selection("cm", "m"))
        val result = top("(12+8)*5", context)
        assertEquals(context.selection, result.draft.selection)
        assertEquals("1", DecimalMath.exact(result.result))
        val reverse = Draft().chooseYear(1975).shortcut(8).swap(book)
        assertEquals(reverse.selection, top("19", reverse).draft.selection)
    }

    @Test fun ambiguousIncompatibleOrIncompleteRequestsNeverSilentlyChangeTheTarget() {
        listOf("100 kg in cm", "3m4g to oz", "10美元转米", "10°C 3°F to K").forEach {
            assertEquals(it, SmartIssue.MISMATCH, answer(it).issue)
        }
        assertEquals(SmartIssue.AMBIGUOUS, answer("3 mil").issue)
        assertEquals(SmartIssue.SAME_UNIT, answer("3m to 米").issue)
        assertEquals(SmartIssue.LIMIT, answer("a".repeat(257)).issue)
        assertEquals(SmartIssue.LIMIT, answer("1m".repeat(13)).issue)
        assertEquals(Problem.DIVISION_BY_ZERO, answer("2/0kg to g").problem)
        assertEquals(Problem.BELOW_ABSOLUTE_ZERO, answer("-1K to C").problem)
        assertEquals(Problem.NEGATIVE_FUEL, answer("-2mpg to km/L").problem)
        assertEquals(Problem.TOO_LONG, answer("9".repeat(129) + "kg").problem)
        assertEquals(Problem.RANGE, answer("1e999 km to m").problem)
        listOf("5 ft to", "5??", "5kg 20", "2^3 m", "2 3 kg", "2kg to made up",
            "3km 4 minutes", "10 USD to 1975 CAD", "100 USD + 20 EUR", "5kg to kg").forEach {
            assertTrue(it, answer(it).offers.isEmpty())
        }
    }

    @Test fun fractionsFromRecipesAndEverydayPhrasing() {
        for (q in listOf("1½ cups to mL", "1 1/2 cups to mL", "一又二分之一杯换毫升")) {
            checkValue(q, "354.88235475", "mL")
        }
        checkValue("½ kg to g", "500", "g")
        checkValue("¾ cup to tbsp", "12", "tbsp")
        checkValue("四分之一小时是多少分钟", "15", "min")
        checkValue("1 in in cm", "2.54", "cm")
        checkValue("15转每分换赫兹", "0.25", "Hz")
        checkValue("一米七五是多少厘米", "175", "cm")
        assertEquals(top("100CNY to USD").result, top("100元人民币能换多少美元").result)
        assertEquals(top("1 USD (1975) to HKD").result, top("1975年的一美元相当于现在的多少港币").result)
        assertEquals(Problem.DIVISION_BY_ZERO, answer("1 1/0 cup").problem)
        assertEquals(SmartIssue.UNKNOWN, answer("1 3/2 cup").issue)
    }

    @Test fun suggestionsAlwaysApplyBackToTheCalculator() {
        for (c in Category.entries) {
            val result = answer("123", Draft(c))
            assertEquals(c.name, 4, result.offers.size)
            for (offer in result.offers) {
                assertTrue(offer.draft.selection.validFor(c))
                assertEquals(offer.result, offer.draft.preview(book).result)
            }
        }
        val random = Random(905)
        val alphabet = "零两一百半点,三5.3g°F#1e+−|10×\n\tu^m㎡/[]\$万亿()01234😀"
        repeat(1600) {
            val input = buildString { repeat(random.nextInt(260)) { append(alphabet.random(random)) } }
            val result = answer(input)
            assertTrue(result.offers.isNotEmpty() || result.issue != null || result.problem != null)
        }
    }
}
