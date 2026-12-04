package cn.tonglu.app.ui.community

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

internal data class CommunityPostMedia(val markdown: String, val images: List<String>, val extraImages: Int)

private const val layoutPrefix = "<!--taimi:post-layout="

internal data class CommunityPostContent(val layout: CommunityPostLayout?, val markdown: String)

// 放在正文末行，兼容不读取版式的客户端按正文开头生成摘要。
internal fun encodeCommunityPostLayout(layout: CommunityPostLayout, markdown: String): String =
    "$markdown\n\n$layoutPrefix${layout.wireName}-->"

internal fun decodeCommunityPostLayout(body: String): CommunityPostContent {
    val marker = body.substringAfterLast('\n')
    val layout = CommunityPostLayout.entries.firstOrNull { marker == "$layoutPrefix${it.wireName}-->" }
        ?: return CommunityPostContent(null, body)
    val content = body.substringBeforeLast('\n', "").removeSuffix("\r")
    return CommunityPostContent(layout, if (content.endsWith("\r\n")) content.dropLast(2) else content.removeSuffix("\n"))
}

// 与 backend/src/posts/image-gate.ts 的默认站内域名一致。只在图片语法或图片 URL 中识别。
private val mediaHosts = setOf("newrain.top", "useall.top", "dl.useall.top")
private val ignoredMedia = Regex("""(?s:<!--.*?-->|```.*?```|~~~.*?~~~)|`[^`\n]*`""")
private val mediaReferences = Regex("""(?m)^[ \t]{0,3}\[([^]\n]+)]\s*:[ \t]*(<[^>\n]+>|\S+)""")
private val inlineMedia = Regex("""(!?)\[([^]\n]*)]\(\s*(<[^>\n]+>|(?:[^\s()]|\([^()]*\))+)\s*(?:["'][^"'\n]*["'])?\s*\)""")
private val linkedMedia = Regex("""!\[([^]\n]*)]\s*\[([^]\n]*)]""")
private val htmlMedia = Regex("""<img\s[^>]*>""", RegexOption.IGNORE_CASE)
private val imageSource = Regex("""\s+src\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
private val bareMedia = Regex("""(?<![\w/])https?://[^\s<>"')\]，。；！？、]+""", RegexOption.IGNORE_CASE)
private val imageExtension = Regex("""\.(?:jpe?g|png|webp|gif)$""", RegexOption.IGNORE_CASE)
private val mediaTokens = Regex(
    listOf(ignoredMedia, mediaReferences, inlineMedia, linkedMedia, htmlMedia, bareMedia)
        .joinToString("|") { "(?:${it.pattern})" },
    RegexOption.IGNORE_CASE,
)

internal fun parseCommunityPostMedia(body: String): CommunityPostMedia =
    parsePostMedia(body, allowedHosts = mediaHosts)

/**
 * 帖子正文里的图片抽取。
 *
 * 社区帖只信任站内图床；广场/社团帖沿用原来 `postImageUrls` 的口径（任意 https），
 * 但仍要求图片语法或图片后缀，避免把普通链接误当图片。抽出来的图片交给
 * `PostMediaGrid` 显示，正文里的语法被移除，避免详情页同一张图渲染两遍。
 */
internal fun parsePostMedia(body: String, allowedHosts: Set<String>? = null): CommunityPostMedia {
    val references = mediaReferences.findAll(ignoredMedia.replace(body, ""))
        .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
    val images = linkedMapOf<URI, String>()
    fun collect(raw: String, embedded: Boolean): Boolean {
        val url = raw.removeSurrounding("<", ">")
        val uri = try {
            URI(url)
        } catch (_: URISyntaxException) {
            return false
        }
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.userInfo != null ||
            (allowedHosts != null && uri.host?.lowercase(Locale.ROOT) !in allowedHosts) ||
            (!embedded && !imageExtension.containsMatchIn(uri.path.orEmpty()))
        ) return false
        images.putIfAbsent(uri, url)
        return true
    }
    val markdown = mediaTokens.replace(body) { token ->
        val value = token.value
        val inline = inlineMedia.matchEntire(value)
        val linked = linkedMedia.matchEntire(value)
        when {
            ignoredMedia.matches(value) || mediaReferences.matches(value) -> value
            inline != null -> {
                val (_, marker, _, url) = inline.groupValues
                // 只处理图片语法；普通链接 [文字](图床地址) 仍是正文链接，不抽成图片。
                if (marker == "!") {
                    if (collect(url, embedded = true)) "" else value.drop(1)
                } else value
            }
            linked != null -> {
                val (_, alt, reference) = linked.groupValues
                val url = references[reference.ifBlank { alt }.lowercase(Locale.ROOT)]
                if (url != null && collect(url, embedded = true)) "" else value.drop(1)
            }
            htmlMedia.matches(value) -> {
                imageSource.find(value)?.groupValues?.drop(1)?.firstOrNull(String::isNotEmpty)
                    ?.let { collect(it, embedded = true) }
                ""
            }
            else -> {
                val url = value.trimEnd('.', ',', ';', '!', '?')
                if (collect(url, embedded = false)) value.drop(url.length) else value
            }
        }
    }
    return CommunityPostMedia(markdown.trim(), images.values.take(9), (images.size - 9).coerceAtLeast(0))
}
