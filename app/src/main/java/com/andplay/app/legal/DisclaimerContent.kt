package com.andplay.app.legal

import com.andplay.app.i18n.AppLanguage

/** Usage notice shown on first launch and in About. */
internal object DisclaimerContent {
    fun sectionsFor(language: AppLanguage.Language): List<Section> = if (language == AppLanguage.Language.EN) sectionsEn else sections

    data class Section(
        val title: String,
        val body: String,
    )

    private val sections =
        listOf(
            Section("非官方声明", "andplay 是实验性项目，与 Apple、小米及汽车厂商无关联，未获官方认证。"),
            Section("驾驶安全", "请停车后连接或设置，驾驶时请勿操作。连接可能中断，请以车辆原厂仪表和导航为准。"),
            Section("使用风险", "本应用按现状提供，不作任何担保。使用风险由你自行承担。在法律允许的范围内，作者和贡献者对因使用或无法使用本应用造成的损失不承担责任。"),
        )

    private val sectionsEn =
        listOf(
            Section(
                "Unofficial project",
                "andplay is experimental. It is unaffiliated with Apple, Xiaomi, or vehicle makers and has no official certification.",
            ),
            Section(
                "Driving safety",
                "Park before connecting or changing settings. Do not operate the app while driving. The connection may drop. Rely on your vehicle’s built-in instruments and navigation.",
            ),
            Section(
                "Use at your own risk",
                "The app is provided as is without warranties. To the extent permitted by law, the authors and contributors are not liable for losses arising from use of the app or inability to use it.",
            ),
        )
}
