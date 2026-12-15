package com.llamacorp.equate.core

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class RegionTest {
    private val book by lazy {
        RateBook.read { name ->
            checkNotNull(javaClass.getResourceAsStream("/$name")).bufferedReader().use { it.readText() }
        }
    }

    @Test fun scriptAndMultilingualRegionsRespectLocalPreferences() {
        fun match(code: String, vararg languages: String) =
            RegionRules.language(code, languages.map(Locale::forLanguageTag))
        assertEquals(9, AppLanguage.entries.map { it.tag }.distinct().size)
        for (language in AppLanguage.entries) {
            assertEquals(language, AppLanguage.forLocale(Locale.forLanguageTag(language.tag)))
            assertEquals(language, AppLanguage.fromTag(language.tag))
        }
        assertEquals(AppLanguage.HANT, AppLanguage.forLocale(Locale.TAIWAN))
        assertEquals(AppLanguage.ZH, AppLanguage.forLocale(Locale.forLanguageTag("zh-Hans-HK")))
        assertEquals("zh-Hans", match("CN", "en-US"))
        listOf("HK", "MO", "TW").forEach { assertEquals("zh-Hant", match(it, "zh-CN")) }
        assertEquals("zh-Hans", match("SG", "zh-CN", "en-US"))
        assertEquals("en", match("SG", "en-US", "zh-CN"))
        assertEquals("fr", match("CA", "ja", "fr-CA"))
        assertEquals("de", match("CH", "it-IT", "de-CH"))
        assertEquals("es", match("MX", "en-GB"))
        assertEquals("pt", match("BR", "de"))
        assertEquals("ko", match("KR"))
        assertEquals("ja", match("JP"))
        assertEquals("", match("SE", "sv-SE"))
        assertEquals("", match("ZZ"))
        assertNull(AppLanguage.fromTag("zh"))
        assertNull(AppLanguage.forLocale(Locale.ITALIAN))
    }

    @Test fun onlySupportedLocalCurrenciesAreSuggested() {
        mapOf("CN" to "CNY", "HK" to "HKD", "CA" to "CAD", "JP" to "JPY",
            "KR" to "KRW", "US" to "USD", "FR" to "EUR", "SG" to "SGD", "BR" to "BRL").forEach {
            assertEquals(it.value, RegionRules.currency(it.key))
        }
        listOf("TW", "ZZ", "zz", "??", "US/EN", "AQ").forEach { assertNull(RegionRules.currency(it)) }
    }

    @Test fun regionalLookupIsBoundedButClockChangesAndNetworkChangesRecover() {
        val day = RegionRules.MAX_AGE_MS
        val retry = RegionRules.RETRY_MS
        assertTrue(RegionRules.due(day, 0, 0))
        assertFalse(RegionRules.due(day, 0, day - retry + 1))
        assertTrue(RegionRules.due(day, 0, day - retry))
        assertFalse(RegionRules.due(day, 1, 1))
        assertTrue(RegionRules.due(day + 1, 1, 1))
        assertTrue(RegionRules.due(day, day - retry, day - retry, true))
        assertFalse(RegionRules.due(day, day - 1, day - 1, true))
        assertTrue(RegionRules.due(day, day + 1, day + 1))
    }

    @Test fun localSuggestionNeverOverridesExplicitTargetsOrARecentPair() {
        fun offers(query: String, local: String?, recent: List<Draft> = emptyList()) =
            SmartConverter.resolve(query, Draft(), book, recent, local).offers
        assertEquals("CNY", offers("10 USD", "CNY").first().draft.selection.to)
        val first = offers("10 USD to HKD", "CNY").first()
        assertEquals("HKD", first.draft.selection.to)
        val suggested = offers("10 USD", "CNY", listOf(first.draft))
        assertEquals(Suggestion.RECENT, suggested.first().reason)
        assertEquals(Suggestion.LOCAL, suggested[1].reason)
        assertTrue(offers("10 USD", "ZZZ").none { it.reason == Suggestion.LOCAL })
        assertTrue(offers("10 USD", "USD").none { it.reason == Suggestion.LOCAL })
        assertTrue(offers("1 kg", "CNY").none { it.reason == Suggestion.LOCAL })
    }

    @Test fun catalogIsCompleteAcrossAllNineLanguages() {
        val units = Category.entries.flatMap { it.units }
        assertEquals(238, units.size)
        for (measure in units) {
            assertEquals(7, UnitNames.aliases(measure).size)
            assertEquals(measure.name, UnitNames.label(measure, AppLanguage.EN))
            for (language in AppLanguage.entries) assertTrue(UnitNames.label(measure, language).isNotBlank())
        }
        assertEquals("奈米", UnitNames.label(Category.LENGTH.unit("nm"), AppLanguage.HANT))
        assertEquals("ナノメートル", UnitNames.label(Category.LENGTH.unit("nm"), AppLanguage.JA))
    }

    @Test fun regionalUnitWordsAndMixedAmountsAreRecognizedLocally() {
        fun verify(input: String, target: String, exact: String, locale: AppLanguage? = null) {
            val answer = SmartConverter.resolve(input, Draft(), book, language = locale)
            val best = checkNotNull(answer.offers.firstOrNull()) { "$input → $answer" }
            assertEquals(input, target, best.draft.selection.to)
            assertEquals(input, 0, exact.toBigDecimal().compareTo(best.result))
        }
        verify("5英尺8英吋是多少釐米", "cm", "172.72")
        verify("一小時三十分鐘換秒", "s", "5400")
        verify("1 公尺換奈米", "nm", "1000000000")
        verify("1 h 30 min → s", "s", "5400")
        verify("2 kilómetros a metros", "m", "2000")
        verify("1,5 kilomètres en mètres", "m", "1500", AppLanguage.FR)
        verify("1,234 Kilometer in Meter", "m", "1234", AppLanguage.DE)
        verify("1.234,5 metros a centímetros", "cm", "123450", AppLanguage.ES)
        verify("1 234,5 mètres en kilomètres", "km", "1.2345", AppLanguage.FR)
        verify("1,234 m to km", "km", "1.234", AppLanguage.EN)
        verify("3 quilogramas para gramas", "g", "3000")
        verify("1キロメートルをメートルに変換", "m", "1000")
        verify("1時間30分 → 秒", "s", "5400")
        verify("2킬로미터를 미터로 변환", "m", "2000")
        verify("1시간 30분 → 초", "s", "5400")
        val usd = SmartConverter.resolve("1975年1美元換港幣", Draft(), book).offers.first().draft.selection
        assertEquals("HKD", usd.to)
        assertEquals(Basis.PURCHASING_POWER, usd.basis)
    }
}
