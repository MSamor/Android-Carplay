<div align="center">
  <img src="site/assets/andplay-icon.png" width="96" height="96" alt="Andplay 图标">
  <h1>Andplay</h1>
  <p><strong>把小米 CarWith 接到无线 CarPlay 车机。</strong></p>
  <p>
    <a href="https://msamor.github.io/andplay-site/">🌐 官网</a> ·
    <a href="https://github.com/MSamor/Android-Carplay/releases/latest">⬇️ 下载 APK</a> ·
    <a href="https://github.com/MSamor/Android-Carplay/issues">💬 反馈问题</a>
  </p>
  <a href="https://github.com/MSamor/Android-Carplay/actions/workflows/android-ci.yml"><img alt="Android CI" src="https://github.com/MSamor/Android-Carplay/actions/workflows/android-ci.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/License-MIT-yellow.svg"></a>
</div>

## 🚘 Andplay 是什么

Andplay 是一个开源 Android 实验项目。它在小米手机上接收 CarWith 的原生画面和声音，将其转发给无线 CarPlay 接收端，并把中控触控传回手机。

- **双屏导航**：支持仪表地图流的接收端可以同时显示中控画面和独立仪表地图。
- **原生声音**：默认使用 CarWith 音频。可在设置中关闭。
- **连接分步显示**：从蓝牙、Wi-Fi、接收端解析到首帧，首页展示当前进度。
- **精简设置**：首次引导依次完成辅助服务、权限、车机选择和连接。常用选项集中在设置页。

## 📲 安装与连接

1. 在 [GitHub Releases](https://github.com/MSamor/Android-Carplay/releases/latest) 下载 `andplay-*.apk`。此仓库当前为私有仓库，下载需要有访问权限的 GitHub 账号。
2. 在支持 CarWith 的小米手机上安装 APK。停车后打开 Andplay，按引导授权并选择支持无线 CarPlay 的接收端。
3. 点击 **连接车机**。需要仪表地图时，开启 **仪表导航**，通过系统无线调试配对启动内置辅助服务，并确认接收端支持独立仪表流。

## 🧪 开发与联调

使用 JDK 21、Android SDK 35 和 Build Tools 35.0.0。通过 `ANDROID_HOME` 或本地 `local.properties` 指定 SDK。

```bash
./gradlew spotlessCheck :app:testStandardDebugUnitTest :app:lintStandardDebug :app:assembleStandardDebug
./gradlew :app:assembleRemoteDebug
```

实车使用 `Standard Release`。调试模拟器上的 DiPlay USB 台架使用 `Remote Debug`，可与正式版并装。USB 台架用于检查 AirPlay 和画面链路，实车无线协商需通过车机验证。

签名发布使用 `vX.Y.Z`，测试发布使用 `vX.Y.Z-test.N`。版本取自 `app/build.gradle.kts`。GitHub 的 **Signed APK** 工作流通过仓库 Actions Secrets 读取 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS` 和 `KEY_PASSWORD`。如果签名密钥保存在本机，可以用 `-Pandplay.requireReleaseSigning=true -Pandplay.releaseTag=vX.Y.Z :app:assembleStandardRelease` 构建并上传 APK。

## 🙏 特别感谢

特别感谢 [mcarplay](https://github.com/wangxso/mcarplay) 项目及其贡献者。**Andplay 基于 mcarplay 开发，延续其 CarWith 到无线 CarPlay 的桥接能力，并精简了首页、设置页和首次连接流程。** mcarplay 源自 [CarDeck](https://github.com/shaonialife/cardeck)，感谢上游作者与所有贡献者。

源码使用 [MIT License](LICENSE)。上游和依赖署名见 [NOTICE](NOTICE) 与 [第三方声明](THIRD_PARTY_NOTICES.md)。

## ⚠️ 使用须知

Andplay 是非官方实验项目，与 Apple、小米及汽车厂商无关联。请停车后配置，驾驶时以原厂仪表和导航为准。应用按现状提供，使用风险由使用者承担。CarPlay 和 AirPlay 是 Apple Inc. 的商标。

## [v0.1.8] - 2026-11-30

> Added an interactive Andplay website and verified signed APK distribution.
> 增加 Andplay 交互官网，提供经验证的签名 APK。

### English

- Added an interactive dual-display and connection demo.
- Consolidated project documentation and updated the release workflow.
- Validation: Android formatting, unit tests, lint and APK signature verification.

### 简体中文

- 新增双屏切换与连接进度的交互演示。
- 将项目使用说明集中到 README，更新签名发布流程。
- 验证：Android 格式检查、单元测试、Lint 与 APK 签名验证。

Full changes / 完整变更: [与上一版本代码对比](https://github.com/MSamor/Android-Carplay/compare/adc5e75af0968c1696b10bbcd62436d33a95d108...v0.1.8)
