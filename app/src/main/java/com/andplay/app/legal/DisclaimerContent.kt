package com.andplay.app.legal

import com.andplay.app.i18n.AppLanguage

/** Concise in-app terms. The repository's DISCLAIMER.md contains the full terms. */
internal object DisclaimerContent {
    fun sectionsFor(language: AppLanguage.Language): List<Section> = if (language == AppLanguage.Language.EN) sectionsEn else sections

    data class Section(
        val title: String,
        val body: String,
    )

    private val sections =
        listOf(
            Section(
                "关于 andplay",
                "andplay 将小米 CarWith 的画面、声音和触控接入无线 CarPlay 接收端。这是非官方实验项目，与 Apple、小米或车厂无关联，未获授权或 MFi 认证。" +
                    "CarPlay、AirPlay 是 Apple 的商标，此处仅说明兼容目标。",
            ),
            Section(
                "驾驶安全",
                "请停车后连接、配对和设置，行驶中只由乘客操作。无线连接可能因干扰、休眠或切网而中断，引起黑屏、触控失灵或导航中断。" +
                    "本应用不能替代原厂导航与仪表。请保留原厂功能作为备份，并对驾驶行为负责。",
            ),
            Section(
                "兼容范围",
                "小米 17 Pro Max（OS4.0.4.0.XPBCNXM、CarWith 4.0.20、小米 CarLife 8.8.4）与 PA2353 平板" +
                    "（Android 14、DiPlay 0.2.21）已验证视频、触控和音乐。导航提示、暂停恢复、长期稳定性及实车仍待验证。" +
                    "其他组合可能不兼容。应用横屏需 Android 14 或更高版本。",
            ),
            Section(
                "权限与隐私",
                "Shizuku 用于虚拟屏、触控、显示状态及兼容设置，CarWith 主链路可独立运行。蓝牙与 Wi‑Fi 用于配对及连接。" +
                    "通知使用权用于播放信息和本地诊断，诊断只记录 CarWith 通知及前台服务标记是否存在。" +
                    "仅录屏音频需要投屏授权。配对资料、设备名、壁纸和设置只保存在本机。应用无广告或统计 SDK。",
            ),
            Section(
                "使用责任",
                "应用按现状提供，无明示或默示担保。使用与配置由你自行决定并承担风险。" +
                    "在法律允许的最大范围内，作者和贡献者对因使用或无法使用造成的直接或间接损失不承担责任。" +
                    "不同意请放弃使用并卸载。项目以 MIT 许可开源，欢迎反馈，修复时间及结果不作承诺。完整条款见仓库 DISCLAIMER.md。",
            ),
        )

    private val sectionsEn =
        listOf(
            Section(
                "About andplay",
                "andplay bridges Xiaomi CarWith video, audio and touch to a wireless CarPlay receiver. This is an unofficial experiment " +
                    "with no affiliation, authorization or MFi certification from Apple, Xiaomi or vehicle makers. " +
                    "CarPlay and AirPlay are Apple trademarks used here to describe compatibility.",
            ),
            Section(
                "Driving safety",
                "Park before connecting, pairing or changing settings. Only a passenger may operate the phone while driving. " +
                    "Interference, sleep or network changes can cause black screens, failed touch or interrupted navigation. " +
                    "Keep factory navigation and instruments as a backup. The app cannot replace them. You are responsible for your driving.",
            ),
            Section(
                "Tested compatibility",
                "Video, touch and music were tested on Xiaomi 17 Pro Max (OS4.0.4.0.XPBCNXM, CarWith 4.0.20, Xiaomi CarLife 8.8.4) " +
                    "with a PA2353 tablet (Android 14, DiPlay 0.2.21). Navigation prompts, pause and resume, long-term stability and " +
                    "real vehicles still need validation. Other setups may fail. Forcing apps to landscape requires Android 14 or later.",
            ),
            Section(
                "Permissions and privacy",
                "Shizuku supports virtual displays, touch, display state and compatibility settings. The main CarWith path can run " +
                    "independently. Bluetooth and Wi-Fi handle pairing and connection. Notification access shows media info and locally " +
                    "checks only for a CarWith notification and foreground-service flag. Only screen-capture audio needs projection " +
                    "permission. Pairing data, device names, wallpaper and settings stay on the phone. There are no ads or analytics SDKs.",
            ),
            Section(
                "Your responsibility",
                "The app is provided as is, without express or implied warranties. Use and configure it at your own risk. " +
                    "To the extent allowed by law, authors and contributors are not liable for direct or indirect losses from use " +
                    "or inability to use it. If you disagree, decline and uninstall. The project is MIT-licensed. Feedback is welcome, " +
                    "with no promised fix or timeline. See DISCLAIMER.md in the repository for the full terms.",
            ),
        )
}
