<div align="center">
  <img src="site/assets/andplay-icon.png" width="96" height="96" alt="Andplay 图标">
  <h1>Andplay</h1>
  <p><strong>把小米 CarWith 接到无线 CarPlay 车机。</strong></p>
  <p>
    <a href="https://msamor.github.io/Android-Carplay/">🌐 官网</a> ·
    <a href="https://github.com/MSamor/Android-Carplay/releases/latest">⬇️ 下载 APK</a> ·
    <a href="https://github.com/MSamor/Android-Carplay/issues">💬 反馈问题</a>
  </p>
  <a href="https://github.com/MSamor/Android-Carplay/actions/workflows/android-ci.yml"><img alt="Android CI" src="https://github.com/MSamor/Android-Carplay/actions/workflows/android-ci.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/License-MIT-yellow.svg"></a>
</div>

## 🤔为什么要做这个？
我的座驾长安UNIV有两个屏，官方的三指飞屏导航就没有红路灯倒计时，也没有车道级导航。我对车机的最终期待就是仪表盘用作导航，支持红绿灯和车道级，中控屏听歌做其他的事情。官方车机一言难尽，就是不实现这个功能，从技术上其实很简单。最近了解到diplay火了，支持carplay无线连接车机，不用买协议盒子了。其中九月季大佬还支持了三指飞屏的univ版本，能分屏了。这不就是我想要的么，但是他喵的我用安卓啊，买个苹果？不喜欢用苹果的嘛。那咋办，用安卓ICCOA协议转carplay试试，这不，前人栽树后人乘凉了，mcarplay支持协议转换。
基于上述两个前辈的贡献，我做了这个项目，使用我的小米手机carwith协议转carplay通过diplay实现仪表导航和中控的听歌的分开操作，不是简单的镜像。这个项目还简化的操作流程，并针对univ做了专项优化。其他车机也能尝试，但是没有实机测试过。

至于为啥没有直接用diauto？因为这样车机只需要装一个软件，后续就算用原生carplay也能直接用。并且diplay有现成的飞屏包，哈哈哈🐶

如果觉得好用，麻烦点个star⭐，意见和建议欢迎讨论！

## 效果
![demonstration.jpg](docs/demonstration.jpg)

## 🚘 Andplay 是什么

Andplay 是一个开源 Android 实验项目。它在小米手机上接收 CarWith 的原生画面和声音，将其转发给无线 CarPlay 接收端，并把中控触控传回手机。

- **双屏导航**：支持仪表地图流的接收端可以同时显示中控画面和独立仪表地图。
- **DiPlay 连接**：支持通过局域网连接 DiPlay。
- **原生声音**：默认使用 CarWith 音频。可在设置中关闭。
- **连接分步显示**：从蓝牙、Wi-Fi、接收端解析到首帧，首页展示当前进度。
- **精简设置**：首次引导依次完成辅助服务、权限、车机选择和连接。常用选项集中在设置页。

## 📲 安装与连接

1. 在 [GitHub Releases](https://github.com/MSamor/Android-Carplay/releases/latest) 下载 `andplay-*.apk`。
2. 在支持 CarWith 的小米手机上安装 APK。停车后打开 Andplay，按引导授权并选择支持无线 CarPlay 的接收端。
3. 点击 **连接车机**。需要仪表地图时，开启 **仪表导航**，通过系统无线调试配对启动内置辅助服务，并确认接收端支持独立仪表流。

### 连接 DiPlay

在 DiPlay 端选择 **Existing Wi-Fi / Same LAN**，让手机和 DiPlay 连接同一个路由器。在 Andplay 里选中 DiPlay，发起连接。出现 Wi-Fi 确认时可以选择使用当前 Wi-Fi。

**实车兼容性**：目前仅在 **长安 UNI-V 2022 款尊贵型** 搭配 **`diplay_changan` 版** 的组合上通过实车测试。其他车型、配置或 DiPlay 版本的使用效果无法保证。

## 🧪 开发与联调

使用 JDK 21、Android SDK 35 和 Build Tools 35.0.0。通过 `ANDROID_HOME` 或本地 `local.properties` 指定 SDK。

```bash
./gradlew spotlessCheck :app:testStandardDebugUnitTest :app:lintStandardDebug :app:assembleStandardDebug
./gradlew :app:assembleRemoteDebug
```

无线连接使用 `Standard Release`。DiPlay USB 台架使用 `Remote Debug`，可与正式版并装，用来检查 AirPlay 和画面链路。

签名发布使用 `vX.Y.Z`，测试发布使用 `vX.Y.Z-test.N`。版本取自 `app/build.gradle.kts`。GitHub 的 **Signed APK** 工作流通过仓库 Actions Secrets 读取 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS` 和 `KEY_PASSWORD`。如果签名密钥保存在本机，可以用 `-Pandplay.requireReleaseSigning=true -Pandplay.releaseTag=vX.Y.Z :app:assembleStandardRelease` 构建并上传 APK。

## 🙏 特别感谢

特别感谢 [mcarplay](https://github.com/wangxso/mcarplay) 项目及其贡献者。**Andplay 基于 mcarplay 开发，延续其 CarWith 到无线 CarPlay 的桥接能力，并精简了首页、设置页和首次连接流程。** mcarplay 源自 [CarDeck](https://github.com/shaonialife/cardeck)，感谢上游作者与所有贡献者。

源码使用 [MIT License](LICENSE)。上游和依赖署名见 [NOTICE](NOTICE) 与 [第三方声明](THIRD_PARTY_NOTICES.md)。

## ⚠️ 使用须知

Andplay 是非官方实验项目，与 Apple、小米及汽车厂商无关联。请停车后配置，驾驶时以原厂仪表和导航为准。应用按现状提供，使用风险由使用者承担。CarPlay 和 AirPlay 是 Apple Inc. 的商标。
