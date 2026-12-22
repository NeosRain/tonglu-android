package cn.tonglu.app.ui.community

import cn.tonglu.app.R
import cn.tonglu.app.data.PostDto
import kotlinx.coroutines.CancellationException

internal enum class CommunityHomeTab(val savedValue: String, val label: Int) {
    Following("following", R.string.community_following),
    Recommended("recommended", R.string.community_headlines),
    Circles("circles", R.string.community_circles),
}

internal val communityFeedTabs = CommunityHomeTab.entries

// 短窗口保留可滚动的列表首项，为频道和帖子留出空间。
internal fun showBannerBelowSearch(tab: CommunityHomeTab, search: String, heightDp: Int): Boolean =
    tab == CommunityHomeTab.Recommended && search.isBlank() && heightDp >= 560

internal fun restoreCommunityHomeTab(saved: String?): CommunityHomeTab =
    CommunityHomeTab.entries.firstOrNull { it.savedValue == saved } ?: CommunityHomeTab.Recommended

/** 推荐流用页号，其余信息流用游标。 */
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
 * 保留服务端榜单顺序。空榜或请求失败时，只对推荐流头一页按已有互动数重排。
 * 取消必须继续向上抛，否则切页时旧请求会被当成一次失败。
 */
internal suspend fun loadHotWithFallback(
    hot: suspend () -> List<PostDto>,
    recommended: suspend () -> List<PostDto>,
    onFallback: (Throwable) -> Unit,
): List<PostDto> {
    val ranked = try {
        hot()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (failure: Exception) {
        onFallback(failure)
        emptyList()
    }
    if (ranked.isNotEmpty()) return ranked
    return recommended().take(POST_PAGE_SIZE).sortedByDescending(::postEngagement)
}

internal fun postEngagement(post: PostDto): Long {
    val counts = post._count
    return 2L * (counts?.likes ?: 0) + 3L * (counts?.comments ?: 0) + 2L * (counts?.favorites ?: 0)
}
