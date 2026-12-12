package cn.tonglu.app.ui.community

import cn.tonglu.app.data.school.CommunityScope

import android.content.Context
import androidx.annotation.Keep
import cn.tonglu.app.data.LinkedPackDto
import cn.tonglu.app.data.community.BoardDto
import cn.tonglu.app.data.community.TopicDto
import cn.tonglu.app.ui.media.DraftImageFiles
import cn.tonglu.app.ui.media.moveSelectedImage
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

@Keep
internal enum class CommunityPostKind(val label: String) { Dynamic("动态"), Article("图文") }

@Keep
internal enum class CommunityPostLayout(val wireName: String, val hasCover: Boolean = false) {
    Grid("grid"),
    Cover("cover", hasCover = true),
    Article("article"),
    ArticleCover("article-cover", hasCover = true),
}

@Keep
internal data class DraftImage(val id: String, val uri: String, val pickerUri: String? = null) {
    val token: String get() = "![图片](taimi-draft:$id)"

    fun edited(newUri: String): DraftImage =
        copy(uri = newUri, pickerUri = pickerUri ?: uri.takeIf { it.startsWith("content:") })
}

@Keep
internal data class CommunityDraft(
    val id: String = UUID.randomUUID().toString(),
    val kind: CommunityPostKind = CommunityPostKind.Dynamic,
    val layout: CommunityPostLayout = CommunityPostLayout.Grid,
    val category: String = "WALL",
    val title: String = "",
    val body: String = "",
    val board: BoardDto? = null,
    val topics: List<TopicDto> = emptyList(),
    val visibility: String = "PUBLIC",
    val linkedPack: LinkedPackDto? = null,
    val photos: List<DraftImage> = emptyList(),
    val cover: DraftImage? = null,
    val scope: CommunityScope? = null,
) {
    val inlinePhotos: List<DraftImage> get() {
        val byId = photos.associateBy(DraftImage::id)
        return draftImageTokens.findAll(body).mapNotNull { byId[it.groupValues[1]] }.toList()
    }

    val publishPhotos: List<DraftImage> get() =
        if (kind == CommunityPostKind.Article) listOfNotNull(cover) + inlinePhotos else photos

    val hasContent: Boolean get() =
        title.isNotBlank() || body.isNotBlank() || publishPhotos.isNotEmpty() || linkedPack != null

    fun replaceImage(id: String, uri: String): CommunityDraft =
        if (cover != null && cover.id == id) copy(cover = cover.edited(uri))
        else copy(photos = photos.map { if (it.id == id) it.edited(uri) else it })

    fun removeImage(id: String): CommunityDraft =
        if (cover?.id == id) copy(cover = null) else copy(photos = photos.filterNot { it.id == id })

    fun moveInlinePhoto(from: Int, to: Int): String {
        val inline = inlinePhotos.distinctBy(DraftImage::id)
        val ordered = moveSelectedImage(inline, from, to)
        if (ordered === inline) return body
        val replacements = inline.zip(ordered).associate { (previous, next) -> previous.id to next.token }
        return draftImageTokens.replace(body) { replacements[it.groupValues[1]] ?: it.value }
    }

    fun publishBody(uploaded: Map<String, String>): String {
        val article = kind == CommunityPostKind.Article
        val wireLayout = if (!article) layout else if (cover == null) CommunityPostLayout.Article else CommunityPostLayout.ArticleCover
        val leadingPhotos = if (article) listOfNotNull(cover) else photos
        val content = draftImageTokens.replace(body) { match ->
            uploaded[match.groupValues[1]]?.let(::postPhotoMarkdown) ?: ""
        }.trim()
        val markdown = (leadingPhotos.map { postPhotoMarkdown(uploaded.getValue(it.id)) } + content)
            .filter(String::isNotBlank).joinToString("\n\n")
        return encodeCommunityPostLayout(wireLayout, markdown)
    }
}

internal const val COMPOSER_PHOTO_LIMIT = 9
internal val draftImageTokens = Regex("""!\[图片]\(taimi-draft:([a-f0-9-]{36})\)""")

private fun postPhotoMarkdown(url: String): String = "![图片](${url.replace("(", "%28").replace(")", "%29")})"

internal fun movePostPhoto(photos: List<DraftImage>, from: Int, to: Int): List<DraftImage> =
    moveSelectedImage(photos, from, to)

internal class CommunityDraftStore(
    private val read: () -> String?,
    private val write: (String) -> Unit,
    private val onDelete: (String) -> Unit = {},
) {
    private val gson = Gson()
    private val type = object : TypeToken<List<CommunityDraft>>() {}.type

    fun all(): List<CommunityDraft> = read()?.let { gson.fromJson<List<CommunityDraft>>(it, type) }.orEmpty()

    fun save(draft: CommunityDraft): List<CommunityDraft> =
        update(listOf(draft) + all().filterNot { it.id == draft.id })

    fun delete(id: String): List<CommunityDraft> =
        update(all().filterNot { it.id == id }).also { onDelete(id) }

    private fun update(drafts: List<CommunityDraft>): List<CommunityDraft> {
        write(gson.toJson(drafts))
        return drafts
    }
}

internal fun communityDraftStore(context: Context, username: String): CommunityDraftStore {
    // 用户名与 SessionStore 一致，即使旧会话还没有 userId 也能找回本机草稿。
    val preferences = context.getSharedPreferences("community_post_drafts", Context.MODE_PRIVATE)
    return CommunityDraftStore(
        read = { preferences.getString(username, null) },
        write = { check(preferences.edit().putString(username, it).commit()) { "本机草稿写入失败" } },
        onDelete = { DraftImageFiles(context, it).prune(emptySet()) },
    )
}
