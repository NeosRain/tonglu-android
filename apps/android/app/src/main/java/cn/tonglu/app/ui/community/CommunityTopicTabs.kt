package cn.tonglu.app.ui.community

import cn.tonglu.app.data.TongluApi
import cn.tonglu.app.data.community.TopicDto
import retrofit2.HttpException

/**
 * 社区首页固定的话题标签。
 *
 * 12-03 决定不再为「食堂 / 吐槽 / 找搭子」单独建圈子，改用同名话题；
 * 标签始终显示，有没有话题、有没有帖子由内容区表达。
 */
internal val feedTopicNames = listOf("食堂", "吐槽", "找搭子")

internal const val FEED_TOPIC_TAB_PREFIX = "topic:"

internal fun topicTab(name: String): String = FEED_TOPIC_TAB_PREFIX + name

internal fun feedTopicNameOf(tab: String): String? =
    tab.takeIf { it.startsWith(FEED_TOPIC_TAB_PREFIX) }
        ?.removePrefix(FEED_TOPIC_TAB_PREFIX)
        ?.takeIf { it.isNotBlank() }

/**
 * 话题名比较口径：去掉首尾空白与前导 `#`，大小写不敏感。
 *
 * 只在比较时归一化，展示仍然用服务端原名。
 */
internal fun normalizeTopicName(raw: String): String {
    var name = raw.trim()
    while (name.startsWith("#")) name = name.removePrefix("#").trim()
    return name.lowercase()
}

internal fun findTopicByName(topics: List<TopicDto>, name: String): TopicDto? {
    val wanted = normalizeTopicName(name)
    if (wanted.isEmpty()) return null
    return topics.firstOrNull { normalizeTopicName(it.name) == wanted }
}

/**
 * 按名字解析话题 id：先查热门，再翻完 `topics` 列表。
 *
 * 服务端没有该话题时返回 null（不是错误）；其它网络错误原样抛出，由列表层展示重试。
 * 旧服务没有 `topics/hot` 时按空热门处理，继续走 `topics`。
 */
internal suspend fun resolveTopicForTab(api: TongluApi, name: String): TopicDto? {
    if (normalizeTopicName(name).isEmpty()) return null
    findTopicByName(hotTopicsOrEmpty(api), name)?.let { return it }
    var cursor: String? = null
    val visited = mutableSetOf<String>()
    while (true) {
        val page = api.communityTopics(cursor)
        findTopicByName(page, name)?.let { return it }
        val next = page.lastOrNull()?.id ?: return null
        if (page.size < DIRECTORY_PAGE_SIZE || !visited.add(next)) return null
        cursor = next
    }
}

private suspend fun hotTopicsOrEmpty(api: TongluApi): List<TopicDto> = try {
    api.communityHotTopics()
} catch (error: HttpException) {
    if (error.code() == 404) emptyList() else throw error
}
