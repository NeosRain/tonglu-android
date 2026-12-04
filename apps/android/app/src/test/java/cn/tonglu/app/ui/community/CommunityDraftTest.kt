package cn.tonglu.app.ui.community

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import cn.tonglu.app.data.community.BoardDto
import cn.tonglu.app.data.community.TopicDto
import org.junit.Assert.*
import org.junit.Test

class CommunityDraftTest {
    private var saved: String? = null
    private fun openStore() = CommunityDraftStore(read = { saved }, write = { saved = it })
    private val firstImage = DraftImage("00000000-0000-0000-0000-000000000001", "content://documents/first")
    private val secondImage = DraftImage("00000000-0000-0000-0000-000000000002", "content://documents/second")

    @Test fun restoresArticleWithOriginalImageUrisAndDestinationAfterReopeningStore() {
        val draft = CommunityDraft(
            kind = CommunityPostKind.Article, title = "食堂新菜单", body = "午饭\n${secondImage.token}",
            board = BoardDto("official:WALL", "校园墙", "", "OFFICIAL", "WALL", null, "ACTIVE"),
            topics = listOf(TopicDto("", "食堂", null, null)), visibility = "PUBLIC",
            cover = firstImage, photos = listOf(secondImage),
        )
        openStore().save(draft)

        val restored = openStore().all().single()
        assertEquals(draft, restored)
        assertEquals(listOf(firstImage, secondImage), restored.publishPhotos)
    }

    @Test fun savingExistingDraftReplacesOnlyThatDraftAndKeepsItsLayout() {
        val draft = CommunityDraft(body = "初稿", layout = CommunityPostLayout.Cover, photos = listOf(firstImage))
        val other = CommunityDraft(body = "另一篇")
        val store = openStore()
        store.save(draft)
        store.save(other)
        val updated = draft.copy(body = "续写")
        store.save(updated)

        assertEquals(listOf(updated, other), openStore().all())
    }

    @Test fun deletionRemovesOnlyRequestedDraftFromStorage() {
        val draft = CommunityDraft(body = "删除我")
        val other = CommunityDraft(body = "保留我")
        val store = openStore()
        store.save(draft)
        store.save(other)
        store.delete(draft.id)

        assertEquals(listOf(other), openStore().all())
    }

    @Test fun bothComposerEntriesKeepUnresolvedTopicFromFeed() {
        val target = feedComposeTarget("找搭子", null)

        for (kind in CommunityPostKind.entries) {
            assertEquals(listOf(TopicDto("", "找搭子", null, null)), newCommunityDraft(target, kind).topics)
        }
    }

    @Test fun wireLayoutRoundTripsAndPreservesOrdinaryMarkdownForOldPosts() {
        val markdown = "正文\n\n![图片](https://dl.useall.top/one.jpg)\n"
        for (layout in CommunityPostLayout.entries) {
            assertEquals(CommunityPostContent(layout, markdown), decodeCommunityPostLayout(encodeCommunityPostLayout(layout, markdown)))
        }
        assertEquals(CommunityPostContent(null, markdown), decodeCommunityPostLayout(markdown))
        val unknown = "$markdown\n\n<!--taimi:post-layout=future-->"
        assertEquals(CommunityPostContent(null, unknown), decodeCommunityPostLayout(unknown))
    }

    @Test fun articlePublishesCoverFirstAndReplacesLocalTokenInPlace() {
        val coverUrl = "https://dl.useall.top/cover.jpg"
        val inlineUrl = "https://dl.useall.top/inline.jpg"
        val draft = CommunityDraft(
            kind = CommunityPostKind.Article, cover = firstImage, photos = listOf(secondImage),
            body = "前段\n\n${secondImage.token}\n\n后段",
        )
        val body = draft.publishBody(mapOf(firstImage.id to coverUrl, secondImage.id to inlineUrl))
        val content = decodeCommunityPostLayout(body)

        assertEquals(CommunityPostLayout.ArticleCover, content.layout)
        assertEquals("![图片]($coverUrl)\n\n前段\n\n![图片]($inlineUrl)\n\n后段", content.markdown)
        assertEquals(listOf(coverUrl, inlineUrl), parseCommunityPostMedia(content.markdown).images)
    }

    @Test fun movingPhotoAcrossRowsChangesTheFirstImageAndKeepsRemainingOrder() {
        val photos = (0 until COMPOSER_PHOTO_LIMIT).map { DraftImage(it.toString(), "content://documents/$it") }

        assertEquals(listOf("8", "0", "1", "2", "3", "4", "5", "6", "7"),
            movePostPhoto(photos, 8, 0).map(DraftImage::id))
        assertEquals(photos, movePostPhoto(photos, 0, 9))
    }

    @Test fun removingGridImageKeepsTheOrderOfRemainingPhotos() {
        val third = DraftImage("third", "content://documents/third")
        val draft = CommunityDraft(photos = listOf(firstImage, secondImage, third))

        assertEquals(listOf(firstImage, third), draft.removeImage(secondImage.id).photos)
    }

    @Test fun movingArticleImagesKeepsTheTextBetweenTheirSlots() {
        val draft = CommunityDraft(kind = CommunityPostKind.Article, photos = listOf(firstImage, secondImage),
            body = "开头\n${firstImage.token}\n正文\n${secondImage.token}\n结尾")

        assertEquals("开头\n${secondImage.token}\n正文\n${firstImage.token}\n结尾", draft.moveInlinePhoto(1, 0))
    }

    @Test fun replacingAnImageKeepsItsGridPosition() {
        val third = DraftImage("third", "content://documents/third")
        val selected = secondImage.copy(pickerUri = "content://media/external/images/media/2")
        val draft = CommunityDraft(photos = listOf(firstImage, selected, third))
        val replacement = "file:///data/user/0/cn.tonglu.app/files/community-draft-images/edit.jpg"

        assertEquals(listOf(firstImage, selected.copy(uri = replacement), third),
            draft.replaceImage(secondImage.id, replacement).photos)
    }

    @Test fun replacingTheArticleCoverKeepsItFirst() {
        val draft = CommunityDraft(kind = CommunityPostKind.Article, cover = firstImage,
            photos = listOf(secondImage), body = secondImage.token)
        val edited = draft.replaceImage(firstImage.id, "file:///data/user/0/cn.tonglu.app/files/cover.jpg")

        assertEquals(listOf(firstImage.copy(uri = "file:///data/user/0/cn.tonglu.app/files/cover.jpg", pickerUri = firstImage.uri), secondImage),
            edited.publishPhotos)
    }

    @Test fun reopeningAnEditedArticleKeepsItsPrivateImageUriAndBodyPosition() {
        val cached = firstImage.copy(uri = "file:///data/user/0/cn.tonglu.app/files/community-draft-images/original.image",
            pickerUri = firstImage.uri)
        val draft = CommunityDraft(kind = CommunityPostKind.Article, cover = cached,
            photos = listOf(secondImage), body = "上文\n${secondImage.token}\n下文")
        val editedUri = "file:///data/user/0/cn.tonglu.app/files/community-draft-images/edit.png"
        openStore().save(draft.replaceImage(secondImage.id, editedUri))

        val restored = openStore().all().single()
        assertEquals(draft.body, restored.body)
        assertEquals(listOf(cached, secondImage.copy(uri = editedUri, pickerUri = secondImage.uri)), restored.publishPhotos)
    }

    @Test fun backspaceAfterInlinePictureRemovesTheWholePictureToken() {
        val prefix = "开始"
        val suffix = "结束"
        val previous = TextFieldValue(prefix + firstImage.token + suffix)
        val next = TextFieldValue(prefix + firstImage.token.dropLast(1) + suffix)

        assertEquals(TextFieldValue(prefix + suffix, TextRange(prefix.length)), editAroundDraftImages(previous, next))
    }
}
