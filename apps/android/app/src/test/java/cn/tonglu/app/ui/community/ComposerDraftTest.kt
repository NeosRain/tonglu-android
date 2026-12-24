package cn.tonglu.app.ui.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerDraftTest {
    private var stored: String? = null
    private val store = CommunityDraftStore(read = { stored }, write = { stored = it })

    private fun autoSave(saved: CommunityDraft? = null) = ComposerDraftAutoSave(
        saved, saveDraft = { store.save(it); true }, deleteDraft = { store.delete(it) },
    )

    @Test
    fun `切后台后草稿已保存`() {
        // 场景：发帖写到一半切到后台，进程被回收后重开，草稿箱里有刚写的标题和正文（issue #148）
        assertTrue(autoSave().onStop(CommunityDraft(title = "标题", body = "正文")))
        val restored = CommunityDraftStore(read = { stored }, write = { stored = it }).all().single()
        assertEquals("标题", restored.title)
        assertEquals("正文", restored.body)
    }

    @Test
    fun `发布成功后没有残留草稿`() {
        // 场景：切过后台自动存了草稿，回来发布成功，草稿箱是空的，再切后台也不会又存一份（issue #148）
        val draft = CommunityDraft(body = "正文")
        val autoSave = autoSave()
        autoSave.onStop(draft)
        autoSave.onPublished()
        assertTrue(store.all().isEmpty())
        assertFalse(autoSave.onStop(draft))
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun `不保存退出后没有残留草稿`() {
        // 场景：切过后台自动存了草稿，回来选「不保存」退出，草稿箱是空的（issue #148）
        val autoSave = autoSave()
        autoSave.onStop(CommunityDraft(body = "正文"))
        autoSave.onDiscard()
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun `改旧草稿后不保存仍是原来的内容`() {
        // 场景：打开存过的草稿改了几个字又切过后台，选「不保存」后草稿箱里还是改之前的内容（issue #148）
        val original = CommunityDraft(body = "旧内容")
        store.save(original)
        val autoSave = autoSave(original)
        autoSave.onStop(original.copy(body = "改过的内容"))
        autoSave.onDiscard()
        assertEquals("旧内容", store.all().single().body)
    }

    @Test
    fun `内容删空后切后台不留草稿`() {
        // 场景：切过后台自动存了草稿，回来把内容全删掉再切后台，草稿箱是空的（issue #148）
        val draft = CommunityDraft(body = "正文")
        val autoSave = autoSave()
        autoSave.onStop(draft)
        assertFalse(autoSave.onStop(draft.copy(body = "")))
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun `键盘开着时返回先收键盘`() {
        // 场景：发帖编辑器键盘开着按返回，第一次只收键盘不弹保存草稿（issue #149）
        assertEquals(ComposerBackStep.HideKeyboard, composerBackStep(imeVisible = true, panelOpen = false))
        assertEquals(ComposerBackStep.HideKeyboard, composerBackStep(imeVisible = true, panelOpen = true))
    }

    @Test
    fun `键盘收起后返回询问保存`() {
        // 场景：发帖编辑器键盘收起后按返回，弹出保存草稿确认（issue #149）
        assertEquals(ComposerBackStep.RequestClose, composerBackStep(imeVisible = false, panelOpen = false))
        assertEquals(ComposerExitAction.Confirm,
            composerExitAction(hasContent = true, submitting = false, preparingPhotos = false, published = false, keepClosing = false))
    }
}
