package cn.tonglu.app.share

import java.net.URI
import java.net.URISyntaxException

/**
 * 帖子链接的**唯一**拼装 / 解析入口（Android 侧）。
 *
 * 规则与网页版 `apps/web/utils/appLinks.ts` 保持一致：
 * - 网页地址：`https://www.newrain.top/post/{id}`
 * - App Links：`https://www.newrain.top/post/{id}`（可带 query / hash / 末尾斜杠）
 * - 自定义 scheme：`taimilin://post/{id}`
 *
 * 帖子 id 只接受 `[A-Za-z0-9_-]{10,64}`，并且**不做二次解码** ——
 * `%2F`、`%41` 这类编码值直接判非法，避免解码后又拼出别的 path。
 */
internal object PostShareLinks {

    /** 正式站。App Links 的 host 必须与 assetlinks.json 所在域名一致。 */
    const val POST_WEB_ORIGIN = "https://www.newrain.top"
    const val POST_WEB_HOST = "www.newrain.top"
    const val ANDROID_SCHEME = "taimilin"

    /** 后端 Post.id 是 cuid；放宽到 10–64 位字母数字，拒绝路径 / 空白 / 编码绕过。 */
    private val POST_ID_RE = Regex("^[A-Za-z0-9_-]{10,64}$")

    /** 标题为空时，正文最多取多少个字。 */
    private const val FALLBACK_BODY_CHARS = 30

    /** 分享文案里固定出现的一行标题。 */
    private const val SHARE_PREFIX = "【瓶盖校区】"

    fun isValidPostId(value: String?): Boolean = value != null && POST_ID_RE.matches(value)

    fun postWebUrl(postId: String): String = "$POST_WEB_ORIGIN/post/$postId"

    /**
     * 系统分享面板要发的正文：
     * `【瓶盖校区】{标题，空则正文前 30 字}\nhttps://www.newrain.top/post/{id}`
     *
     * 标题 / 正文里的换行一律换成空格：分享目标（微信、QQ、短信）里多出来的换行
     * 会把链接挤到看不见的位置，也会让「一行标题」这个格式失效。
     * 标题不截断；只有标题为空时才用正文前 30 字兜底。
     */
    fun buildPostShareText(title: String?, body: String?, postId: String): String {
        val head = title?.let(::singleLine)?.takeIf { it.isNotBlank() }
            ?: body?.let(::singleLine)?.take(FALLBACK_BODY_CHARS).orEmpty()
        return "$SHARE_PREFIX$head\n${postWebUrl(postId)}"
    }

    /**
     * 从 App Links / 自定义 scheme 里取出合法帖子 id；不是帖子链接就返回 null。
     *
     * 支持：
     * - `https://www.newrain.top/post/{id}`（可带 query / hash / 末尾斜杠）
     * - `taimilin://post/{id}`
     *
     * 不接受 http、其它 host、其它 path。这里读的是 [URI.getRawPath]，
     * 不使用会解码的 [URI.getPath] —— 帖子 id 本身只有字母数字，
     * 编码过的值直接判非法，免得解码后再拼出路径。
     */
    fun parsePostId(uri: String?): String? {
        if (uri == null) return null
        val text = uri.trim()
        if (text.isEmpty()) return null

        val parsed = try {
            URI(text)
        } catch (_: URISyntaxException) {
            return null
        }

        val scheme = parsed.scheme?.lowercase() ?: return null
        val host = parsed.host?.lowercase() ?: return null
        return when (scheme) {
            "https" -> {
                if (host != POST_WEB_HOST) return null
                idFromPath(parsed.rawPath, "/post/")
            }
            ANDROID_SCHEME -> {
                if (host != "post") return null
                idFromPath(parsed.rawPath, "/")
            }
            else -> null
        }
    }

    private fun idFromPath(pathname: String?, prefix: String): String? {
        if (pathname == null || !pathname.startsWith(prefix)) return null
        var id = pathname.substring(prefix.length)
        if (id.endsWith("/")) id = id.dropLast(1)
        return id.takeIf(::isValidPostId)
    }

    /** 换行折成空格并去掉首尾空白；连续换行只留一个空格。 */
    private fun singleLine(text: String): String =
        text.replace(Regex("[\\r\\n]+"), " ").trim()
}
