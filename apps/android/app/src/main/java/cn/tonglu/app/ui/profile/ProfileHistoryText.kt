package cn.tonglu.app.ui.profile

import cn.tonglu.app.ui.markdownExcerpt
import cn.tonglu.app.ui.square.postImageUrls
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.LinkMap
import org.intellij.markdown.parser.MarkdownParser

internal const val PROFILE_HISTORY_PREVIEW_LIMIT = 5

internal fun <T> profileHistoryPreview(posts: List<T>): List<T> = posts.take(PROFILE_HISTORY_PREVIEW_LIMIT)

internal data class ProfileHistoryThumbnail(val url: String?, val initial: String)

internal fun profileHistoryThumbnail(body: String, avatarUrl: String?, author: String): ProfileHistoryThumbnail {
    val name = author.trim().ifBlank { "同学" }
    return ProfileHistoryThumbnail(
        postImageUrls(body).firstOrNull() ?: avatarUrl?.takeIf { it.isNotBlank() },
        name.substring(0, Character.charCount(name.codePointAt(0))),
    )
}

internal fun profileHistoryTitle(title: String?, author: String): String =
    title?.trim()?.takeIf { it.isNotEmpty() } ?: "${author.trim().ifBlank { "同学" }}的动态"

internal fun profileHistorySummary(body: String): String {
    if ('[' !in body && '<' !in body) return markdownExcerpt(body)
    val tree = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable)
        .buildMarkdownTreeFromString(body as CharSequence)
    val links = LinkMap.buildLinkMap(tree, body)
    val text = StringBuilder()
    var copiedUntil = 0
    fun replace(node: ASTNode, replacement: CharSequence) {
        text.append(body, copiedUntil, node.startOffset).append(replacement)
        copiedUntil = node.endOffset
    }
    fun visit(node: ASTNode) {
        when (node.type) {
            MarkdownElementTypes.IMAGE, MarkdownElementTypes.LINK_DEFINITION -> replace(node, " ")
            MarkdownElementTypes.INLINE_LINK, MarkdownElementTypes.FULL_REFERENCE_LINK -> {
                val label = node.children.first { it.type == MarkdownElementTypes.LINK_TEXT }
                text.append(body, copiedUntil, node.startOffset)
                copiedUntil = label.startOffset + 1
                label.children.forEach(::visit)
                text.append(body, copiedUntil, label.endOffset - 1)
                copiedUntil = node.endOffset
            }
            MarkdownElementTypes.SHORT_REFERENCE_LINK -> {
                val label = body.substring(node.startOffset, node.endOffset)
                if (links.getLinkInfo(label) != null) replace(node, label.substring(1, label.lastIndex))
            }
            MarkdownElementTypes.AUTOLINK -> replace(node, body.substring(node.startOffset + 1, node.endOffset - 1))
            else -> node.children.forEach(::visit)
        }
    }
    visit(tree)
    text.append(body, copiedUntil, body.length)
    return markdownExcerpt(text.toString())
}
