# Equate 第三方许可与数据归属

核对日期为 2026-12-14，适用于 3.0.0、3.1.0 和 3.2.0。3.1.0 的本地语法、词典扩展、推荐逻辑与图标为项目内独立实现，未增加运行时依赖或云端模型。应用内可从 Settings → Data and licenses → Open source 离线阅读[数据归属](app/src/main/assets/notices.txt)、[Apache License 2.0 英文全文](app/src/main/assets/licenses/Apache-2.0.txt)及[发布运行时组件版本](app/src/main/assets/licenses/runtime-components.txt)。各来源保留其自身权利。本项目原创代码及原创文档采用 [MIT 许可证](LICENSE)。第三方组件、数据和服务保留各自的许可及使用条件。

## 3.2.0 新增网络服务

- [Rates by Exchangerate.dev](https://exchangerate.dev) 提供应用内的盘中指示性外汇行情。[免费档限制](https://exchangerate.dev/free-plan-limits)和[使用条款第 2 节](https://exchangerate.dev/terms)要求展示来源链接。盘中页面固定显示以上可点击的英文署名。应用按服务响应展示报价时间和延迟，按 USD 单一快照换算。仅缓存于设备私有目录。应用和交付报告均不分发该服务的批量报价或数据集，测试用例采用合成值。主换算器、历史与每日页使用独立的欧洲央行等参考数据。
- [Country.is](https://country.is/) 在用户启用按 IP 匹配后，通过公开的 [HTTPS 接口](https://api.country.is/) 推断国家或地区。服务会看到网络出口 IP。应用跳过响应的 IP 字段，只保存地区代码、检查时间与语言选项。切换为手动语言或跟随系统会删除匹配的地区。未打包第三方地址库，未申请 GPS 定位权限。
- 新增的语言映射、行情页、汇率换算及针对本项目编写的单位词表沿用现有 Android 与 Kotlin 依赖。开发时使用系统自带的简繁转换辅助校对繁体资源，运行时不包含额外语言库。币别地区映射及本地化名称也使用 Android 的 Locale 和 Currency。

## 数据集

| 归属与原始资料 | 使用方式与范围 | 授权及变更 |
|---|---|---|
| **Source: ECB statistics.** 欧洲中央银行[欧元外汇参考汇率](https://www.ecb.europa.eu/stats/policy_and_exchange_rates/euro_reference_exchange_rates/html/index.en.html)，[每日 XML](https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml) | [随包 XML](app/src/main/assets/ecb-daily.xml) 取自 2026-12-11 公布的快照。在线更新请求同一地址。 | 按 [ESCB 统计数据再使用政策](https://www.ecb.europa.eu/stats/ecb_statistics/governance_and_quality_framework/html/usage_policy.en.html) 标注来源，逐字节保留 XML 与元数据。欧元基准值 1 和各币种交叉换算由应用计算，仅供参考。 |
| **U.S. Bureau of Labor Statistics**，全美城市消费者、所有项目、未经季调的 CPI-U 年平均指数，1982–84 = 100。原始[历史表](https://www.bls.gov/cpi/tables/supplemental-files/historical-cpi-u-202410.pdf)及[年度表](https://www.bls.gov/regions/mid-atlantic/data/ConsumerPriceIndexAnnualandSemiAnnual_Table.htm) | [年份与指数两列](app/src/main/assets/cpi-us.csv)，1913–2025 共 113 年，按年度平均值录入。2025 年采用 BLS 公布的 321.943，依据有数据的 11 个月，未自行补齐 10 月。 | BLS 的统计资料为[公有领域资料](https://www.bls.gov/opub/copyright-information.htm)。保留数值和年度口径，应用自行计算指数比值。 |
| **The World Bank, World Development Indicators**，[Official exchange rate (LCU per US$, period average), PA.NUS.FCRF](https://data.worldbank.org/indicator/PA.NUS.FCRF)。上游为 International Financial Statistics database, International Monetary Fund (IMF)。[原始 CSV 压缩包](https://api.worldbank.org/v2/en/indicator/PA.NUS.FCRF?downloadformat=csv) | 2026-11-11 数据版本。[应用摘录](app/src/main/assets/wdi-usd.csv)包含 1960–2025 年的 30 列，计入 USD 基准共 1,615 个有效值。 | 指标页面列明 [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)，另见[世界银行数据目录许可条款](https://datacatalog.worldbank.org/public-licenses)。[提取脚本](tools/import_wdi.py)筛选经济体和可用年份、按当前币种面额过滤并转置。保留原始小数，空缺不插值。 |

数据供应方未对本应用或计算结果作背书。CPI 购买力换算与当年名义年均汇率是两种独立计算。跨货币比值、购买力展示、结果舍入及交互由 Equate 实现。

随包数据的 SHA-256 如下，可用 `shasum -a 256` 复核。

`文件` | SHA-256
---|---
`ecb-daily.xml` | `4ef29add9d31dfdd2f962b4b9fdf8409aef93cfc80c941f2f85d50f7d8b4529f`
`cpi-us.csv` | `1dcc41019f56cfc37fef825f5266f3f05ced13c00272ea72248daaf615ebf5bc`
`wdi-usd.csv` | `533c806d5528e540d407b970761e5117b5ffad00701467eeafc7b1cbc3611977`
原 WDI ZIP，未随包分发 | `e02ef1f67a3947dd31d6bf18a7002872f828b42e68de09253a1cf0a2bba0170b`

## APK 运行时组件

按 Gradle `:app:releaseRuntimeClasspath` 解析到 72 个外部制品。核对 Maven POM、父级 POM 及 JAR/AAR 内声明后，适用 [Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0)。[逐项清单](app/src/main/assets/licenses/runtime-components.txt)列出含传递依赖的完整版本。发布时 R8 可能移除未用代码。

| 作者或维护组织 | 组件 |
|---|---|
| The Android Open Source Project 与 AndroidX 贡献者 | [AndroidX](https://github.com/androidx/androidx) 和 View Binding 共 63 个制品，含 Activity、AppCompat、Core、Fragment、Lifecycle、SavedState、WorkManager、Room 等。 |
| Google 及贡献者 | [Material Components for Android](https://github.com/material-components/material-components-android) 1.14.0、[Error Prone](https://github.com/google/error-prone) annotations 2.15.0、[Guava](https://github.com/google/guava) listenablefuture 1.0，后者沿用 guava-parent 26.0-android 的 Apache-2.0 声明。 |
| JetBrains 及贡献者 | [Kotlin](https://github.com/JetBrains/kotlin) stdlib 2.2.21、[kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) Android 和 core-jvm 1.11.0、[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) core-jvm 1.7.3、[JetBrains annotations](https://github.com/JetBrains/java-annotations) 23.0.0。 |
| The JSpecify Authors | [JSpecify](https://github.com/jspecify/jspecify) 1.0.0。 |

## 构建与测试

- 工程包含 [Gradle](https://github.com/gradle/gradle) 8.14.9 Wrapper，保留启动脚本的原有版权信息。附 [Gradle LICENSE](gradle/licenses/Gradle-LICENSE.txt) 和 [NOTICE](gradle/licenses/Gradle-NOTICE.txt)。构建工具分发包由 Wrapper 按 SHA-256 校验下载。
- Android Gradle Plugin 8.13.2、Kotlin Gradle Plugin 2.2.21 和 [AndroidX Test](https://github.com/android/android-test)（含 Espresso、UIAutomator）适用 Apache-2.0。Android SDK、系统镜像与 JDK 由开发环境提供。
- JVM 测试使用 [JUnit 4.13.2](https://github.com/junit-team/junit4/blob/main/LICENSE-junit.txt)（EPL-1.0）和 [Hamcrest](https://github.com/hamcrest/JavaHamcrest)（BSD-3-Clause）。这些测试框架不进入应用的 Release 运行时清单。

## 仅作设计与技术调研的项目

[Equate](https://github.com/EvanRespaut/Equate)、[Converter NOW](https://github.com/ferraridamiano/ConverterNOW)、[Unitto](https://github.com/sadellie/unitto)、[Calculator You](https://github.com/forzzzzz/Calculator-You) 采用 GPL-3.0。[Unit Converter Ultimate](https://github.com/physphil/UnitConverterUltimate) 与 [EvalEx](https://github.com/ezylang/EvalEx) 采用 Apache-2.0。具体取舍见[开发前方案](docs/技术借鉴与优化方案.md)。项目独立编写 Kotlin、XML、图标路径和表达式语法，未移植上述六个项目的源代码、图片、文案文件或数据库。包名和指定控件文案按兼容性要求设置。
