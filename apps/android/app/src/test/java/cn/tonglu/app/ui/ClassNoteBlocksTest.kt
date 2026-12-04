package cn.tonglu.app.ui

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassNoteBlocksTest {
    private val a = ClassNoteBlock.Text("a", NoteDocument("  上课\n\n", "<p><strong>上课</strong></p>", "**上课**"))
    private val b = ClassNoteBlock.Image("b", "photo.jpg")
    private val c = ClassNoteBlock.Audio("c", "clip.m4a", "期末复习")
    private val note = ClassNote("note", 50L, "第一节", listOf(a, b, c))
    private val original = ClassNoteCollection(notes = listOf(note))

    @Test fun orderedBlocksAndTrashRoundTrip() {
        val state = original.deleteBlock(note.id, b.id, 100L)
        assertEquals(state, ClassNoteCollection.fromJson(JSONObject(state.toJson().toString())))
    }

    @Test fun legacyAttachmentsKeepVisibleOrderAndRichRepresentations() {
        val row = legacy().put("html", a.document.html).put("markdown", a.document.markdown)
            .put("extraImages", JSONArray(listOf("extra.jpg")))
            .put("extraAudio", JSONArray(listOf("extra.m4a")))
        val migrated = ClassNote.fromJson(row)
        assertEquals(note.id, migrated.id)
        assertEquals(note.time, migrated.time)
        assertEquals(note.title, migrated.title)
        assertEquals(a.document, (migrated.blocks.first() as ClassNoteBlock.Text).document)
        assertEquals(listOf("photo.jpg", "extra.jpg", "clip.m4a", "extra.m4a"), migrated.blocks.mapNotNull { it.mediaName })
        assertEquals(migrated, ClassNote.fromJson(row))
    }

    @Test fun inlineMediaIsExtractedBetweenRichTextWithoutDuplicatingAttachments() {
        val row = legacy().put("text", "前后结束")
            .put("html", """<p><strong>前<img src="photo.jpg">后</strong></p><audio><source src="clip.m4a"></audio><p>结束</p>""")
        row.remove("audio")
        val blocks = ClassNote.fromJson(row) { it == "clip.m4a" }.blocks
        assertEquals(listOf("前", "photo.jpg", "后", "clip.m4a", "结束"), blocks.map {
            if (it is ClassNoteBlock.Text) it.document.text.trim() else it.mediaName
        })
        assertEquals("<p><strong>后</strong></p>", (blocks[2] as ClassNoteBlock.Text).document.html)
    }

    @Test fun dragUsesStableKeysInBothDirections() {
        val moved = note.blocks.moveNoteBlock(b.id, c.id)
        assertEquals(listOf(a, c, b), moved)
        assertEquals(note.blocks, moved.moveNoteBlock(b.id, c.id))
    }

    @Test fun deletedBlockReturnsToItsOriginalPosition() {
        val deleted = original.deleteBlock(note.id, b.id, 100L)
        assertEquals(listOf(a, c), deleted.notes.single().blocks)
        assertEquals(note, deleted.restore(deleted.trash.single().id).notes.single())
    }

    @Test fun missingNeighborsRestoreAtEnd() {
        val deleted = original.deleteBlock(note.id, b.id, 100L)
            .save(note.copy(blocks = listOf(ClassNoteBlock.Text("new", NoteDocument("新文字")))))
        val restored = deleted.restore(deleted.trash.single().id)
        assertEquals(listOf("new", b.id), restored.notes.single().blocks.map { it.id })
    }

    @Test fun blockCanRestoreWhenItsParentNoteIsInTrash() {
        val deleted = original.deleteBlock(note.id, b.id, 100L).deleteNote(note.id, 200L)
        val restored = deleted.restore(deleted.trash.first { it.block != null }.id)
        assertEquals(listOf(note), restored.notes)
        assertTrue(restored.trash.isEmpty())
    }

    @Test fun wholeNoteRestoresItsIdentityAndOrder() {
        val deleted = original.deleteNote(note.id, 100L)
        assertTrue(deleted.notes.isEmpty())
        assertEquals(original, deleted.restore(deleted.trash.single().id))
    }

    @Test fun expirationIncludesTheThirtiethDayAndRetainsFilesStillInUse() {
        val another = note.copy(id = "another", blocks = listOf(c.copy(id = "otherAudio")))
        val deletedAt = 100L
        val deleted = original.save(another).deleteNote(note.id, deletedAt)
        assertEquals(deleted, deleted.expire(deletedAt + classNoteTrashRetention - 1L))
        val expired = deleted.expire(deletedAt + classNoteTrashRetention)
        assertTrue(expired.trash.isEmpty())
        assertEquals(listOf(another), expired.notes)
        assertEquals(setOf(b.file), expired.pendingMediaDeletion)
    }

    private fun legacy() = JSONObject().put("id", note.id).put("time", note.time).put("title", note.title)
        .put("text", a.document.text).put("image", b.file).put("audio", c.file)
}
