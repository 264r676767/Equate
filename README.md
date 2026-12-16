# Equate

Android 单位、汇率与表达式换算器。实验二交付版本为 **3.2.0**，包名为 `com.llamacorp.equate`，适用于 Android 8.0 及以上。

**[开发过程及 Prompt](docs/实验二开发过程.md)**　[各阶段 Token 用量](docs/token-usage.csv)　[环境与验收](docs/语言与行情升级验收.md)　[技术选型](docs/技术借鉴与优化方案.md)　[第三方许可](THIRD_PARTY_LICENSES.md)

## 可直接验证的三个例子

| 原生单位换算 | 自然语言输入 | 离线参考价 |
|:---:|:---:|:---:|
| ![10 平方英寸换成英亩](reports/3.2.0/evidence/r8-api36/05-acres.png) | ![输入身高得到 172.72 厘米](reports/3.2.0/evidence/r8-api36/16-height.png) | ![欧洲央行每日参考价与缓存日期](reports/3.2.0/evidence/languages/daily-zh.png) |

- 面积换算在 Area 中选择 IN²，输入 `10` 后点 ACRE。结果为 `1.59422507907e-6` 英亩。
- 点“智能换算”，输入 `5英尺8英寸是多少厘米`，程序会合并成 68 英寸并换算为 172.72 厘米。点击结果可继续运算。
- 选择 Currency，点 `USD/[1975]` 可按购买力或当年汇率换算。点击“行情”查看盘中指示价或每日参考价。网络不可用时可以继续使用已验证的缓存。盘中页打开期间每 5 分钟检查更新，[免费报价](https://exchangerate.dev/free-plan-limits)通常约延迟 15 分钟。
- 设置支持跟随系统、手动切换九种语言及选择按 IP 匹配。启用地区查询前会说明用途并请求确认。换算和智能识别无需上传输入内容。

## 编译和测试

使用 JDK 17、Android SDK 36 及 Build Tools 35.0.0，配置 `JAVA_HOME` 和 `ANDROID_HOME` 后在工程根目录执行。首次构建需要联网。

```sh
./gradlew :core:test :app:verifyRuntimeNotices assembleDebug assembleRelease lintDebug lintRelease
```

可安装的调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。若要在单独的 Android 模拟器中复测全部界面用例，运行 `./gradlew connectedDebugAndroidTest`。该操作会重置被测应用数据。发布构建默认未签名。

| 核对内容 | Android 8.0 | Android 15 | Android 16 |
|---|---:|---:|---:|
| Android 测试 | [38/38](reports/3.2.0/logs/api26.txt) | [38/38](reports/3.2.0/logs/api35.txt) | [38/38](reports/3.2.0/logs/api36.txt) |
| 优化包原生与智能操作 | [63 + 40](reports/3.2.0/logs/r8-api26.txt) | [63 + 40](reports/3.2.0/logs/r8-api35.txt) | [63 + 40](reports/3.2.0/logs/r8-api36.txt) |
| 界面语言 | [9/9](reports/3.2.0/logs/languages-api26.txt) | [9/9](reports/3.2.0/logs/languages-api35.txt) | [9/9](reports/3.2.0/logs/languages-api36.txt) |

[43 项 JVM 测试](reports/3.2.0/logs/jvm.txt)均已通过。下载仓库后可在浏览器本地打开 [reports/index.html](reports/index.html)，逐项对照截图、原生控件和日志。另有[自动刷新与断网重启记录](reports/3.2.0/logs/online.txt)。

## 工程目录和版本

- [core](core/src/main/kotlin/com/llamacorp/equate/core) 是纯 Kotlin 计算库，包含单位定义、BigDecimal 运算、表达式、自然语言解析和地区选择规则。
- [app](app/src/main/java/com/llamacorp/equate) 包含原生界面、状态管理和缓存。随包历史数据放在 [assets](app/src/main/assets)。
- [JVM 测试](core/src/test/kotlin/com/llamacorp/equate/core)、[设备测试](app/src/androidTest/java/com/llamacorp/equate) 和 [核验脚本](tools) 覆盖计算、输入边界、恢复与联网行为。

`v3.0.0` 和 `v3.1.0` 由已保存的交付压缩包提取，`v3.2.0` 来自完成验收的工程。三个标签用于比较归档源码，提交日期是归档日期。安装包、构建缓存、私钥及原始会话未入库。

## 开源许可

项目原创代码与原创文档采用 [MIT 许可证](LICENSE)。第三方组件、汇率和通胀数据及网络服务遵循[各自的许可与使用条件](THIRD_PARTY_LICENSES.md)。
