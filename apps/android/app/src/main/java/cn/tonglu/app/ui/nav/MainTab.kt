package cn.tonglu.app.ui.nav

internal enum class MainTab(val title: String) {
    Home("首页"), Community("社区"), Books("二手书"), Profile("我的");

    val hasSearch: Boolean get() = this == Home || this == Community
}

internal fun mainTabs(communityAvailable: Boolean): List<MainTab> =
    MainTab.entries.filter { it != MainTab.Community || communityAvailable }

internal fun restoreMainTab(saved: String, communityAvailable: Boolean): MainTab {
    val tab = when (saved) {
        "0", "1", "学习" -> MainTab.Home
        // 旧社区关闭时，「我的」在第 2 位；启用时，第 2 位是「社区」。
        "2" -> if (communityAvailable) MainTab.Community else MainTab.Profile
        "3" -> MainTab.Profile
        "广场", "社团" -> MainTab.Community
        else -> MainTab.entries.firstOrNull { it.name == saved || it.title == saved } ?: MainTab.Home
    }
    return if (tab == MainTab.Community && !communityAvailable) MainTab.Home else tab
}

/** 分页器的页 key。用名字而不是枚举本身：枚举的 hashCode 每次启动都变，进程重建后页内 rememberSaveable 会对不上（issue #148）。 */
internal fun mainPageKey(tab: MainTab): String = tab.name
