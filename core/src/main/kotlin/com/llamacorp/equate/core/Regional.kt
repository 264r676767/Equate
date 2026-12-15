package com.llamacorp.equate.core

import java.util.Currency
import java.util.Locale

/** Stable language codes are stored independently of the localized display text. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    EN("en", "English"), ZH("zh-Hans", "简体中文"), HANT("zh-Hant", "繁體中文"),
    JA("ja", "日本語"), KO("ko", "한국어"), ES("es", "Español"),
    FR("fr", "Français"), DE("de", "Deutsch"), PT("pt", "Português");

    companion object {
        fun forLocale(locale: Locale): AppLanguage? = when {
            locale.language == "zh" && (locale.script == "Hant" ||
                locale.script.isEmpty() && locale.country in setOf("HK", "MO", "TW")) -> HANT
            locale.language == "zh" -> ZH
            else -> entries.find { it.tag == locale.language }
        }
        fun fromTag(tag: String) = entries.firstOrNull { it.tag == tag }
    }
}

object RegionRules {
    const val IP = "ip"
    const val SYSTEM = "system"
    const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    const val RETRY_MS = 15L * 60 * 1000
    private val countries = Locale.getISOCountries().toSet()
    private val choices = buildMap {
        fun row(codes: String, vararg languages: AppLanguage) {
            codes.split(' ').forEach { put(it, languages.toList()) }
        }
        row("CN", AppLanguage.ZH)
        row("HK MO TW", AppLanguage.HANT)
        row("JP", AppLanguage.JA)
        row("KR KP", AppLanguage.KO)
        row("US GB AU NZ IE JM TT BS BB NG GH KE ZA PH IN", AppLanguage.EN)
        row("CA", AppLanguage.EN, AppLanguage.FR)
        row("SG", AppLanguage.EN, AppLanguage.ZH)
        row("CH", AppLanguage.DE, AppLanguage.FR)
        row("BE LU", AppLanguage.FR, AppLanguage.DE)
        row("DE AT LI", AppLanguage.DE)
        row("FR MC GF GP RE MQ YT PF NC SN CI NE BF CG CD CM ML GA TG BJ MG HT", AppLanguage.FR)
        row("AR BO CL CO CR CU DO EC ES GQ GT HN MX NI PA PE PR PY SV UY VE", AppLanguage.ES)
        row("BR PT AO MZ CV GW ST TL", AppLanguage.PT)
    }

    fun valid(country: String): Boolean = country in countries

    /** Preserve the system preference in multilingual regions. An empty tag follows the OS. */
    fun language(country: String, system: List<Locale>): String {
        val candidates = choices[country] ?: return ""
        return (system.firstNotNullOfOrNull { locale -> AppLanguage.forLocale(locale)?.takeIf { it in candidates } }
            ?: candidates.first()).tag
    }

    fun currency(country: String): String? {
        if (!valid(country)) return null
        val locale = Locale.Builder().setRegion(country).build()
        return runCatching { Currency.getInstance(locale)?.currencyCode }.getOrNull()
            ?.takeIf { Category.CURRENCY.contains(it) }
    }

    fun due(now: Long, lastSuccess: Long, lastAttempt: Long, changedNetwork: Boolean = false): Boolean {
        val age = now - lastSuccess
        val needsLookup = changedNetwork || lastSuccess <= 0L || age !in 0 until MAX_AGE_MS
        return needsLookup && (lastAttempt <= 0L || now - lastAttempt !in 0 until RETRY_MS)
    }
}
