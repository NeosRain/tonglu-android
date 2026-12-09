package cn.tonglu.app.ui.community

import cn.tonglu.app.R
import cn.tonglu.app.data.PostDto
import kotlinx.coroutines.CancellationException

internal enum class CommunityHomeTab(val savedValue: String, val label: Int) {
    Following("following", R.string.community_following),
    Recommended("recommended", R.string.community_headlines),
    Hot("hot", R.string.community_hot),
    Circles("circles", R.string.community_circles),
}

/** 横幅上可左右切换的三个信息流板块；「圈子」广场不参与滑动。 */
internal val communityFeedTabs = listOf(CommunityHomeTab.Following, CommunityHomeTab.Recommended, CommunityHomeTab.Hot)

internal fun restoreCommunityHomeTab(saved: String?): CommunityHomeTab =
    CommunityHomeTab.entries.firstOrNull { it.savedValue == saved } ?: CommunityHomeTab.Recommended

internal fun communityFeedTabAfterSwipe(tab: CommunityHomeTab, forward: Boolean): CommunityHomeTab {
    val current = communityFeedTabs.indexOf(tab)
    if (current == -1) return tab
    return communityFeedTabs.getOrElse(current + if (forward) 1 else -1) { tab }
}

/** 只取首页信息流需要的三个参数，便于单测确认「热榜请求的 sort 是 hot」。 */
internal typealias CommunityFeedPageLoader = suspend (sort: String, cursor: String?, page: Int?) -> List<PostDto>

internal suspend fun loadCommunityFeedPage(
    load: CommunityFeedPageLoader,
    sort: String,
    cursor: String?,
    page: Int,
): List<PostDto> =
    if (sort == "recommended") {
        if (page <= 500) load(sort, null, page) else emptyList()
    } else {
        load(sort, cursor, null)
    }

/**
 * 先请求今日热榜；404 或任何失败都退回推荐流，不在热榜标签旁提示错误。
 * 取消必须继续向上抛，否则切页时旧请求会被当成一次失败。
 */
internal suspend fun loadHotWithFallback(
    hot: suspend () -> List<PostDto>,
    recommended: suspend () -> List<PostDto>,
    onFallback: (Throwable) -> Unit,
): List<PostDto> = try {
    hot()
} catch (cancel: CancellationException) {
    throw cancel
} catch (failure: Exception) {
    onFallback(failure)
    recommended()
}
