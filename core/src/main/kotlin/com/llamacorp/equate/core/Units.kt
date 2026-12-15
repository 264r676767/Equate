package com.llamacorp.equate.core

import java.math.BigDecimal
import java.text.Normalizer
import java.util.Locale

enum class Category(val title: String) {
    CURRENCY("Currency"), AREA("Area"), LENGTH("Length"), WEIGHT("Weight"),
    TEMPERATURE("Temperature"), VOLUME("Volume"), SPEED("Speed"), TIME("Time"),
    FUEL("Fuel"), DATA("Data"), PRESSURE("Pressure"), ENERGY("Energy"),
    POWER("Power"), ANGLE("Angle"), FREQUENCY("Frequency"), COOKING("Cooking");

    val units: List<Measure> get() = Units.all.getValue(this)
    fun unit(symbol: String): Measure = units.first { it.symbol == symbol }
    fun contains(symbol: String): Boolean = units.any { it.symbol == symbol }
    val initial: Selection get() = Selection(units.first().symbol, units[1].symbol)

    fun search(query: String): List<Measure> {
        val keys = normalize(query).split(' ').filter { it.isNotEmpty() }
        if (keys.isEmpty()) return units.drop(if (this == CURRENCY) 8 else 9) + units.take(if (this == CURRENCY) 8 else 9)
        return units.filter { it.matches(keys) }
            .sortedBy { if (normalize(it.symbol) == keys.first()) 0 else 1 }
    }
}

private fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        .replace("μ", "u").replace("metre", "meter").replace("litre", "liter")
        .replace("^", "").trim()

data class Measure(
    val symbol: String,
    val name: String,
    val aliases: String,
    val numerator: BigDecimal,
    val denominator: BigDecimal,
    val offset: BigDecimal,
    val reciprocal: Boolean
) {
    private val index = normalize("$symbol $name $aliases")
    fun matches(terms: List<String>): Boolean = terms.all { term ->
        term in index || (term.length > 2 && index.split(' ').any { word ->
            var j = 0
            for (ch in word) if (ch == term[j] && ++j == term.length) return@any true
            false
        })
    }
}

/**
 * For ordinary units, base = (amount + offset) × numerator / denominator.
 * A leading ~ indicates base = numerator / (denominator × amount) for fuel economy.
 * Ordering is part of the UI contract. The first extra item is shown first in MORE….
 */
object Units {
    private fun table(rows: String): List<Measure> = rows.trimIndent().lines().map { row ->
        val cells = row.split('|')
        val factor = cells.getOrElse(3) { "1" }
        val parts = factor.removePrefix("~").split('/')
        Measure(
            cells[0], cells[1], cells[2], parts.first().toBigDecimal(),
            parts.getOrElse(1) { "1" }.toBigDecimal(),
            cells.getOrElse(4) { "0" }.toBigDecimal(), factor.startsWith('~')
        )
    }

    val all: Map<Category, List<Measure>> = mapOf(
        Category.CURRENCY to table("""
            USD|US dollar|美元 美金 美国 $
            EUR|Euro|欧元 欧盟 €
            CAD|Canadian dollar|加元 加币 加拿大 C$
            GBP|Pound sterling|英镑 英国 £
            JPY|Japanese yen|日元 日币 日本 ¥
            CNY|Chinese yuan|人民币 中国 RMB 元 ￥
            AUD|Australian dollar|澳元 澳币 澳大利亚
            HKD|Hong Kong dollar|港币 港元 香港 HK$
            CHF|Swiss franc|瑞士法郎
            INR|Indian rupee|印度卢比 ₹
            SGD|Singapore dollar|新加坡元 新币
            KRW|South Korean won|韩元 韩国 ₩
            NZD|New Zealand dollar|新西兰元 纽币
            BRL|Brazilian real|巴西雷亚尔
            CZK|Czech koruna|捷克克朗
            DKK|Danish krone|丹麦克朗
            HUF|Hungarian forint|匈牙利福林
            IDR|Indonesian rupiah|印尼盾 印度尼西亚卢比
            ILS|Israeli new shekel|以色列新谢克尔
            ISK|Icelandic króna|冰岛克朗 krona
            MXN|Mexican peso|墨西哥比索
            MYR|Malaysian ringgit|马来西亚林吉特 马币
            NOK|Norwegian krone|挪威克朗
            PHP|Philippine peso|菲律宾比索
            PLN|Polish złoty|波兰兹罗提 zloty
            RON|Romanian leu|罗马尼亚列伊
            SEK|Swedish krona|瑞典克朗
            THB|Thai baht|泰铢 泰国
            TRY|Turkish lira|土耳其里拉
            ZAR|South African rand|南非兰特
        """),
        Category.AREA to table("""
            IN²|Square inches|平方英寸 sq in|0.00064516
            FT²|Square feet|平方英尺 sq ft|0.09290304
            YD²|Square yards|平方码 sq yd|0.83612736
            ACRE|Acres|英亩 ac|4046.8564224
            MI²|Square miles|平方英里 sq mi|2589988.110336
            CM²|Square centimeters|平方厘米|0.0001
            M²|Square meters|平方米 平米 平方公尺|1
            HA|Hectares|公顷|10000
            KM²|Square kilometers|平方公里 平方千米|1000000
            MM²|Square millimeters|平方毫米|0.000001
            DM²|Square decimeters|平方分米|0.01
            µm²|Square micrometers|平方微米|1e-12
            a|Ares|公亩|100
            亩|Chinese mu|市亩 亩|2000/3
            rood|Roods|英制路得|1011.7141056
        """),
        Category.LENGTH to table("""
            m|Meters|米 公尺|1
            ft|Feet|英尺 foot ′|0.3048
            cm|Centimeters|厘米 公分|0.01
            in|Inches|英寸 inch ″|0.0254
            km|Kilometers|千米 公里|1000
            mi|Miles|英里|1609.344
            mm|Millimeters|毫米|0.001
            yd|Yards|码|0.9144
            nmi|Nautical miles|海里|1852
            nm|Nanometers|纳米 毫微米|1e-9
            µm|Micrometers|微米 microns|1e-6
            dm|Decimeters|分米|0.1
            pm|Picometers|皮米|1e-12
            fm|Femtometers|飞米|1e-15
            Å|Angstroms|埃 ångström|1e-10
            fur|Furlongs|弗隆|201.168
            ftm|Fathoms|英寻|1.8288
            ch|Chains|链|20.1168
            mil|Thousandths of an inch|密耳 thou|0.0000254
            尺|Chinese chi|市尺|1/3
            au|Astronomical units|天文单位|149597870700
            ly|Light-years|光年 lightyears|9460730472580800
            pc|Parsecs|秒差距|30856775814913672.789139379577964716107319211604091798
        """),
        Category.WEIGHT to table("""
            kg|Kilograms|千克 公斤|1000
            lb|Pounds|磅 英磅 lbs|453.59237
            g|Grams|克 公克|1
            oz|Ounces|盎司|28.349523125
            mg|Milligrams|毫克|0.001
            t|Metric tons|公吨 吨 tonnes|1000000
            st|Stones|英石|6350.29318
            ct|Carats|克拉|0.2
            斤|Chinese jin|市斤|500
            gr|Grains|格令 谷 粒|0.06479891
            µg|Micrograms|微克 mcg|1e-6
            ng|Nanograms|纳克|1e-9
            ozt|Troy ounces|金衡盎司|31.1034768
            ton US|Short tons|短吨 美吨|907184.74
            ton UK|Long tons|长吨 英吨|1016046.9088
            两|Chinese liang|市两|50
            dwt|Pennyweights|英钱|1.55517384
        """),
        Category.TEMPERATURE to table("""
            °C|Degrees Celsius|摄氏度 百分度 ℃|1|273.15
            °F|Degrees Fahrenheit|华氏度 ℉|5/9|459.67
            K|Kelvin|开尔文 绝对温标|1
            °R|Degrees Rankine|兰氏度 朗肯|5/9
            °Ré|Degrees Réaumur|列氏度 reaumur|5/4|218.52
            °N|Degrees Newton|牛顿温标|100/33|90.1395
            °De|Degrees Delisle|德利尔温标|-2/3|-559.725
            °Rø|Degrees Rømer|罗默温标 romer|40/21|135.90375
            mK|Millikelvin|毫开尔文|0.001
            µK|Microkelvin|微开尔文|0.000001
            kK|Kilokelvin|千开尔文|1000
        """),
        Category.VOLUME to table("""
            L|Liters|升|1
            gal|US gallons|美制加仑|3.785411784
            mL|Milliliters|毫升|0.001
            fl oz|US fluid ounces|美制液体盎司|0.0295735295625
            m³|Cubic meters|立方米 方|1000
            ft³|Cubic feet|立方英尺|28.316846592
            cm³|Cubic centimeters|立方厘米 cc|0.001
            in³|Cubic inches|立方英寸|0.016387064
            qt|US quarts|美制夸脱|0.946352946
            gal UK|Imperial gallons|英制加仑|4.54609
            pt|US pints|美制品脱|0.473176473
            pt UK|Imperial pints|英制品脱|0.56826125
            bbl|Oil barrels|石油桶|158.987294928
            yd³|Cubic yards|立方码|764.554857984
            µL|Microliters|微升|0.000001
            cL|Centiliters|厘升|0.01
            dL|Deciliters|分升|0.1
        """),
        Category.SPEED to table("""
            km/h|Kilometers per hour|千米每小时 公里每小时 kph kmh|5/18
            mph|Miles per hour|英里每小时 mi/h|0.44704
            m/s|Meters per second|米每秒 mps|1
            kn|Knots|节 kts|1852/3600
            ft/s|Feet per second|英尺每秒 fps|0.3048
            cm/s|Centimeters per second|厘米每秒|0.01
            km/s|Kilometers per second|千米每秒|1000
            m/min|Meters per minute|米每分|1/60
            mi/s|Miles per second|英里每秒|1609.344
            c|Speed of light in vacuum|真空光速|299792458
            in/s|Inches per second|英寸每秒|0.0254
            ft/min|Feet per minute|英尺每分钟|0.3048/60
        """),
        Category.TIME to table("""
            h|Hours|小时 时 hr|3600
            min|Minutes|分钟 分|60
            s|Seconds|秒 sec|1
            ms|Milliseconds|毫秒|0.001
            d|Days|天 日|86400
            wk|Weeks|周 星期|604800
            yr|Julian years|儒略年 365.25 days|31557600
            µs|Microseconds|微秒|1e-6
            ns|Nanoseconds|纳秒|1e-9
            ps|Picoseconds|皮秒|1e-12
            fs|Femtoseconds|飞秒|1e-15
            mo|Mean Gregorian months|月 公历平均 30.436875 days|2629746
            year|Mean Gregorian years|年 公历平均|31556952
            fn|Fortnights|两周|1209600
        """),
        Category.FUEL to table("""
            L/100km|Liters per 100 km|百公里油耗 升每百公里|1
            mpg|Miles per US gallon|每美制加仑英里数|~378.5411784/1.609344
            mpg UK|Miles per imperial gallon|每英制加仑英里数|~454.609/1.609344
            km/L|Kilometers per liter|每升公里数|~100
            L/km|Liters per kilometer|升每公里|100
            mi/L|Miles per liter|每升英里数|~100/1.609344
            km/gal|Kilometers per US gallon|每美制加仑公里数|~378.5411784
            L/100mi|Liters per 100 miles|升每百英里|1/1.609344
            gal/100mi|US gallons per 100 miles|美制加仑每百英里|3.785411784/1.609344
            km/gal UK|Kilometers per imperial gallon|每英制加仑公里数|~454.609
            m/L|Meters per liter|米每升|~100000
        """),
        Category.DATA to table("""
            GB|Gigabytes|吉字节 十亿字节|1000000000
            MB|Megabytes|兆字节 百万字节|1000000
            kB|Kilobytes|千字节|1000
            B|Bytes|字节|1
            bit|Bits|比特 位 b|1/8
            TB|Terabytes|太字节|1e12
            GiB|Gibibytes|二进制吉字节|1073741824
            MiB|Mebibytes|二进制兆字节|1048576
            KiB|Kibibytes|二进制千字节|1024
            TiB|Tebibytes|二进制太字节|1099511627776
            PB|Petabytes|拍字节|1e15
            PiB|Pebibytes|二进制拍字节|1125899906842624
            EB|Exabytes|艾字节|1e18
            kbit|Kilobits|千比特|125
            Mbit|Megabits|兆比特|125000
            Gbit|Gigabits|吉比特|125000000
        """),
        Category.PRESSURE to table("""
            bar|Bars|巴|100000
            psi|Pounds per square inch|磅每平方英寸|4.4482216152605/0.00064516
            Pa|Pascals|帕斯卡|1
            kPa|Kilopascals|千帕|1000
            MPa|Megapascals|兆帕|1e6
            atm|Standard atmospheres|标准大气压|101325
            Torr|Torr|托|101325/760
            hPa|Hectopascals|百帕|100
            mbar|Millibars|毫巴|100
            mmHg|Millimeters of mercury|毫米汞柱|133.322387415
            inHg|Inches of mercury|英寸汞柱|3386.388640341
            GPa|Gigapascals|吉帕|1e9
        """),
        Category.ENERGY to table("""
            kJ|Kilojoules|千焦|1000
            kcal|Kilocalories|千卡 大卡 食物热量|4184
            J|Joules|焦耳|1
            cal|Thermochemical calories|卡路里|4.184
            Wh|Watt-hours|瓦时|3600
            kWh|Kilowatt-hours|千瓦时 度电|3600000
            MJ|Megajoules|兆焦|1e6
            BTU|British thermal units (IT)|英热单位|1055.05585262
            eV|Electronvolts|电子伏特|1.602176634e-19
            GJ|Gigajoules|吉焦|1e9
            MWh|Megawatt-hours|兆瓦时|3.6e9
            erg|Ergs|尔格|1e-7
            ft·lb|Foot-pounds|英尺磅|1.3558179483314004
        """),
        Category.POWER to table("""
            kW|Kilowatts|千瓦|1000
            hp|Mechanical horsepower|英制马力|745.69987158227022
            W|Watts|瓦特|1
            MW|Megawatts|兆瓦|1e6
            GW|Gigawatts|吉瓦|1e9
            mW|Milliwatts|毫瓦|0.001
            PS|Metric horsepower|公制马力|735.49875
            BTU/h|BTU per hour (IT)|英热单位每小时|1055.05585262/3600
            kJ/h|Kilojoules per hour|千焦每小时|1000/3600
            µW|Microwatts|微瓦|1e-6
            kcal/h|Kilocalories per hour|千卡每小时|4184/3600
        """),
        Category.ANGLE to table("""
            °|Degrees|度 deg|1
            rad|Radians|弧度|180/3.141592653589793238462643383279502884197169399375105820974944592307816406286208998628034825342117
            gon|Gradians|百分度 grad|0.9
            turn|Revolutions|周 圈 rev|360
            ′|Arcminutes|角分|1/60
            ″|Arcseconds|角秒|1/3600
            mil|NATO mils|密位|360/6400
            quad|Quadrants|象限|90
            m°|Millidegrees|毫度|0.001
            sext|Sextants|六分仪角|60
            oct|Octants|八分仪角|45
        """),
        Category.FREQUENCY to table("""
            Hz|Hertz|赫兹|1
            kHz|Kilohertz|千赫|1e3
            MHz|Megahertz|兆赫|1e6
            GHz|Gigahertz|吉赫|1e9
            THz|Terahertz|太赫|1e12
            rpm|Revolutions per minute|转每分|1/60
            mHz|Millihertz|毫赫|0.001
            bpm|Beats per minute|拍每分|1/60
            /h|Cycles per hour|周每小时|1/3600
            µHz|Microhertz|微赫|1e-6
            /d|Cycles per day|周每天|1/86400
        """),
        Category.COOKING to table("""
            cup|US cups|美制杯|236.5882365
            tbsp|US tablespoons|美制汤匙 大勺|14.78676478125
            tsp|US teaspoons|美制茶匙 小勺|4.92892159375
            mL|Milliliters|毫升|1
            L|Liters|升|1000
            fl oz|US fluid ounces|美制液体盎司|29.5735295625
            pt|US pints|品脱|473.176473
            qt|US quarts|夸脱|946.352946
            gal|US gallons|加仑|3785.411784
            cup M|Metric cups|公制杯|250
            tbsp M|Metric tablespoons|公制汤匙|15
            tsp M|Metric teaspoons|公制茶匙|5
            cup UK|Imperial cups|英制杯|284.130625
            oz UK|Imperial fluid ounces|英制液体盎司|28.4130625
        """)
    )
}
