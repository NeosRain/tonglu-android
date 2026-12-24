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
    val category: String = WALL_CATEGORY,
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

    fun composerState(legacy: Boolean) = ComposerState(
        draftImageTokens.replace(body, ""), publishPhotos.size, board?.id, category, legacy,
    )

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
        val wireLayout = when {
            !article -> dynamicPostLayout(photos.size)
            cover == null -> CommunityPostLayout.Article
            else -> CommunityPostLayout.ArticleCover
        }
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

/**
 * 编辑中切到后台时把内容存进草稿箱，防止进程被回收后全丢。
 * [saved] 是打开编辑器前草稿箱里已有的那一份；用户选「不保存」时退回它，没有就删掉自动存的这份。
 */
internal class ComposerDraftAutoSave(
    private val saved: CommunityDraft?,
    private val saveDraft: (CommunityDraft) -> Boolean,
    private val deleteDraft: (String) -> Unit,
) {
    private var autoSavedId: String? = null
    private var finished = false

    /** 返回 true 表示这次真的存了。 */
    fun onStop(draft: CommunityDraft): Boolean {
        if (finished) return false
        if (!draft.hasContent) {
            revert()
            return false
        }
        return saveDraft(draft).also { if (it) autoSavedId = draft.id }
    }

    /** 用户点了「保存草稿」：草稿箱里就是最终内容，之后不再动它。 */
    fun onSaved() { finished = true }

    fun onDiscard() {
        finished = true
        revert()
    }

    fun onPublished() {
        finished = true
        (autoSavedId ?: saved?.id)?.let(deleteDraft)
    }

    private fun revert() {
        val id = autoSavedId ?: return
        autoSavedId = null
        if (saved == null) deleteDraft(id) else saveDraft(saved)
    }
}

internal enum class ComposerBackStep { HideKeyboard, ClosePanel, RequestClose }

/** 返回一次只退一步：先收键盘，再收表情等面板，最后才离开编辑器。 */
internal fun composerBackStep(imeVisible: Boolean, panelOpen: Boolean) = when {
    imeVisible -> ComposerBackStep.HideKeyboard
    panelOpen -> ComposerBackStep.ClosePanel
    else -> ComposerBackStep.RequestClose
}

internal enum class ComposerExitAction { Close, Confirm, Wait }

internal fun composerExitAction(
    hasContent: Boolean, submitting: Boolean, preparingPhotos: Boolean, published: Boolean, keepClosing: Boolean,
) = when {
    preparingPhotos -> ComposerExitAction.Wait
    published || keepClosing || !hasContent -> ComposerExitAction.Close
    submitting -> ComposerExitAction.Wait
    else -> ComposerExitAction.Confirm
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
