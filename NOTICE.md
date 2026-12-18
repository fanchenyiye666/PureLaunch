# 依赖和规则来源

- [v2fly/domain-list-community](https://github.com/v2fly/domain-list-community/tree/345470dac5b0f053cfa7733a93a8fc5858baed67)，MIT。过滤后的主机名存放在 app/src/main/assets/hosts.txt，保留[许可证](app/src/main/assets/LICENSE-domain-list.txt)。在项目根目录使用 Python 3.10+ 运行 `python tools/update_rules.py` 从固定版本再生成。仅提取广告标记及少数明确列出的平台，排除大范围整站规则。开发时更新，运行时不联网订阅。
- 另有本地规则列于 Dns.kt。主机名只是过滤候选，可能遗漏广告或影响正常功能。部分主机候选参考[公开规则示例](https://gist.github.com/rocket470/52ed1081993f615553259a822f08cc54)，未照搬关键词封锁。辅助跳过使用通用控件证据，不维护特定应用的点击脚本。未包含第三方安装包或素材。
- [Shizuku API / Provider 13.1.5](https://github.com/RikkaApps/Shizuku-API)，MIT，[许可证](app/src/main/assets/LICENSE-Shizuku.txt)。
- [AndroidX 与 Compose](https://android.googlesource.com/platform/frameworks/support/)、[Kotlin](https://github.com/JetBrains/kotlin)、[Gradle Wrapper](https://github.com/gradle/gradle) 使用 Apache License 2.0。测试使用 [JUnit 4](https://github.com/junit-team/junit4)。
- 第三方许可只覆盖相应组件。项目自身的开源许可尚未由作者选定。
