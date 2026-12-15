package com.llamacorp.equate.core

import java.text.Normalizer
import java.util.Locale

internal data class UnitRef(val category: Category, val symbol: String)
internal data class UnitToken(val length: Int, val candidates: List<UnitRef>)

/** Keep case-sensitive symbols separate from ordinary words. MB/Mb and MW/mW mean different things. */
internal object SmartLexicon {
    private val attachedFraction = Regex("""(?<=\d)(?=[¼½¾⅐⅑⅒⅓⅔⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞])""")
    private val raised = Regex("""(?<=[A-Za-zμµ])\^(?=[23])""")
    fun normalize(raw: String): String = Normalizer.normalize(
        raw.replace(attachedFraction, " ").replace("″", "\"").replace("′", "'"), Normalizer.Form.NFKC
    ).replace('⁄', '/').replace('μ', 'u').replace(raised, "").replace('’', '\'').replace('”', '"')
        .replace('‘', '\'').replace('“', '"').replace('−', '-').replace('–', '-')

    private val spaces = Regex("""\s+""")
    fun compact(text: String) = normalize(text).replace(spaces, "")
    private val exact = mutableMapOf<String, MutableSet<UnitRef>>()
    private val folded = mutableMapOf<String, MutableSet<UnitRef>>()
    private val lengths: List<Int>

    private fun add(ref: UnitRef, word: String, insensitive: Boolean = true) {
        val key = compact(word)
        if (key.isBlank() || key.first().isDigit()) return
        exact.getOrPut(key) { linkedSetOf() }.add(ref)
        if (insensitive) folded.getOrPut(key.lowercase(Locale.ROOT)) { linkedSetOf() }.add(ref)
    }

    private fun variants(category: Category, symbol: String, vararg aliases: String) {
        check(category.contains(symbol))
        aliases.forEach { add(UnitRef(category, symbol), it) }
    }

    init {
        for (c in Category.entries) for (unit in c.units) {
            val ref = UnitRef(c, unit.symbol)
            val name = unit.name
            add(ref, unit.symbol)
            add(ref, name)
            if (name.endsWith("s", ignoreCase = true) && !name.endsWith("us", ignoreCase = true)) {
                add(ref, name.dropLast(1))
            }
            if (c == Category.CURRENCY && !name.endsWith("s")) add(ref, name + "s")
            if (name.contains("meter", true) || name.contains("liter", true)) {
                val british = name.lowercase(Locale.ROOT).replace("meter", "metre").replace("liter", "litre")
                add(ref, british)
                add(ref, british.removeSuffix("s"))
            }
            if (c == Category.AREA && unit.symbol.endsWith("²")) {
                add(ref, "sq" + unit.symbol.dropLast(1))
                add(ref, "sq." + unit.symbol.dropLast(1))
            }
            for (alias in unit.aliases.split(" ")) {
                if (alias in setOf("sq", "in", "ft", "yd", "mi", "days", "′", "″")) continue
                add(ref, alias)
            }
        }
        variants(Category.LENGTH, "ft", "'", "foot")
        variants(Category.LENGTH, "in", "\"", "inch")
        variants(Category.LENGTH, "m", "mtr")
        variants(Category.LENGTH, "µm", "micron")
        variants(Category.WEIGHT, "kg", "kilo", "kilos")
        variants(Category.WEIGHT, "lb", "pound")
        variants(Category.AREA, "IN²", "square inch", "平方吋")
        variants(Category.AREA, "FT²", "square foot")
        variants(Category.AREA, "M²", "平方", "平", "平方公尺")
        variants(Category.AREA, "HA", "hectare")
        variants(Category.VOLUME, "L", "公升")
        variants(Category.VOLUME, "gal", "gallon", "gallons", "加仑")
        variants(Category.VOLUME, "m³", "立方", "cubic metre")
        variants(Category.TIME, "h", "hrs", "钟头", "hr")
        variants(Category.TIME, "min", "mins")
        variants(Category.TIME, "s", "secs", "秒钟")
        variants(Category.TIME, "yr", "yrs")
        variants(Category.TIME, "year", "years")
        variants(Category.SPEED, "km/h", "公里/小时", "千米/小时", "公里/时", "时速")
        variants(Category.SPEED, "m/s", "米/秒", "米每秒钟")
        variants(Category.TEMPERATURE, "°C", "摄氏", "celsius", "centigrade", "degree celsius", "degrees c", "C", "度")
        variants(Category.TEMPERATURE, "°F", "华氏", "fahrenheit", "degree fahrenheit", "degrees f", "F")
        variants(Category.TEMPERATURE, "K", "开氏度", "kelvins")
        variants(Category.CURRENCY, "USD", "美刀", "美圆", "US$", "dollar", "dollars", "刀")
        variants(Category.CURRENCY, "CNY", "块", "块钱", "人民币元", "yuan", "rmb元")
        variants(Category.CURRENCY, "HKD", "港纸", "港幣", "HK dollars")
        variants(Category.CURRENCY, "CAD", "加拿大元", "加拿大币", "CA$")
        variants(Category.CURRENCY, "GBP", "pounds sterling")
        variants(Category.CURRENCY, "EUR", "欧", "euros")
        variants(Category.CURRENCY, "JPY", "日圆", "yen")
        variants(Category.COOKING, "cup", "杯", "cups", "量杯")
        variants(Category.COOKING, "tbsp", "汤匙", "汤勺", "tablespoon", "tablespoons")
        variants(Category.COOKING, "tsp", "茶匙", "teaspoon", "teaspoons")
        variants(Category.ENERGY, "kWh", "千瓦时", "度电")
        variants(Category.DATA, "kbit", "kb", "Kb", "kilobit", "kilobits")
        variants(Category.DATA, "Mbit", "Mb", "megabits")
        variants(Category.DATA, "Gbit", "Gb", "gigabits")
        // Uppercase B is a byte. These shorthand spellings are intentionally case-sensitive.
        add(UnitRef(Category.DATA, "kB"), "KB", false)
        add(UnitRef(Category.DATA, "MB"), "mb", false)
        add(UnitRef(Category.DATA, "GB"), "gb", false)
        lengths = exact.keys.map { it.length }.distinct().sortedDescending()
    }

    fun lookup(raw: String): List<UnitRef> {
        val key = compact(raw)
        return (exact[key] ?: folded[key.lowercase(Locale.ROOT)]).orEmpty().toList()
    }

    fun leading(value: String, acceptEnd: (String) -> Boolean): UnitToken? {
        for (length in lengths) {
            if (length > value.length) continue
            val key = value.take(length)
            val matches = exact[key] ?: folded[key.lowercase(Locale.ROOT)] ?: continue
            // In "1m20cm" the 2 starts the next measure. An area symbol may end the input.
            if (length < value.length && key.last().isDigit() && value[length].isDigit()) continue
            if (acceptEnd(value.drop(length))) return UnitToken(length, matches.toList())
        }
        return null
    }
}
