@file:OptIn(com.mohamedrejeb.richeditor.annotation.ExperimentalRichTextApi::class)
package cn.tonglu.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.outlined.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.model.HeadingStyle
import com.mohamedrejeb.richeditor.ui.BasicRichTextEditor

internal data class NoteDocument(val text: String, val html: String? = null, val markdown: String? = null, val title: String = "")

/** The untouched original remains byte-exact, including indentation and trailing blank lines. */
internal class NoteEditorSession(private val original: NoteDocument) {
    var title by mutableStateOf(original.title)
    val state = RichTextState(historyLimit = 60).apply {
        if (original.html.isNullOrBlank()) setText(original.text) else setHtml(original.html)
    }
    private val loadedHtml = state.toHtml()
    fun document(): NoteDocument {
        val html = state.toHtml()
        return if (html == loadedHtml) original.copy(title = title) else NoteDocument(state.toText(), html, state.toMarkdown(), title)
    }
}

@Composable
internal fun NoteTextEditor(session: NoteEditorSession, modifier: Modifier = Modifier, readOnly: Boolean = false) {
    BasicRichTextEditor(state = session.state, modifier = modifier.semantics { contentDescription = "笔记正文" }, readOnly = readOnly,
        textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 20.sp, lineHeight = 32.sp),
        cursorBrush = SolidColor(AppColors.Accent),
        decorationBox = { field -> Box {
            if (!readOnly && session.state.toText().isEmpty()) Text("开始写这篇笔记…", color = AppColors.TextMuted, fontSize = 20.sp)
            field()
        } })
}

internal class ClassNoteEditing(note: ClassNote?, legacyDraft: String = "") {
    val titleSession = NoteEditorSession(NoteDocument("", title = note?.title.orEmpty()))
    var blocks by mutableStateOf(note?.blocks ?: emptyList())
        private set
    private val editors = mutableStateMapOf<String, NoteEditorSession>()

    init {
        blocks.filterIsInstance<ClassNoteBlock.Text>().forEach { editors[it.id] = NoteEditorSession(it.document) }
        if (legacyDraft.isNotBlank() || note == null) addText(legacyDraft)
    }

    fun textEditor(id: String) = editors.getValue(id)

    fun snapshot(): List<ClassNoteBlock> = blocks.map {
        if (it is ClassNoteBlock.Text) it.copy(document = textEditor(it.id).document()) else it
    }

    fun updateBlocks(value: List<ClassNoteBlock>) {
        val textBlocks = value.filterIsInstance<ClassNoteBlock.Text>()
        editors.keys.toList().filterNot { id -> textBlocks.any { it.id == id } }.forEach(editors::remove)
        textBlocks.forEach { block ->
            if (editors[block.id]?.document() != block.document) editors[block.id] = NoteEditorSession(block.document)
        }
        blocks = value
    }

    fun move(id: String, destination: String) {
        blocks = blocks.moveNoteBlock(id, destination)
    }

    fun addText(text: String = "", after: String? = null): String {
        val block = ClassNoteBlock.Text(java.util.UUID.randomUUID().toString(), NoteDocument(text))
        val current = snapshot()
        val index = current.indexOfFirst { it.id == after }.let { if (it < 0) current.size else it + 1 }
        updateBlocks(current.toMutableList().apply { add(index, block) })
        return block.id
    }

    fun splitText(id: String): String {
        val session = textEditor(id)
        val state = session.state
        val end = state.annotatedString.length
        val cursor = state.selection.end
        val nextId = java.util.UUID.randomUUID().toString()
        fun part(range: TextRange): NoteDocument = if (range.collapsed) NoteDocument("")
        else NoteDocument(state.toText(range), state.toHtml(range), state.toMarkdown(range))
        val before = if (cursor == end) session.document() else part(TextRange(0, cursor))
        val after = part(TextRange(cursor, end))
        updateBlocks(snapshot().flatMap { block ->
            if (block.id == id) listOf(ClassNoteBlock.Text(id, before), ClassNoteBlock.Text(nextId, after))
            else listOf(block)
        })
        return nextId
    }
}

@Composable
internal fun NoteFormattingToolbar(
    session: NoteEditorSession?,
    modifier: Modifier = Modifier,
    focusEditor: () -> Unit,
    onImage: () -> Unit,
    onCamera: () -> Unit,
    onRecord: () -> Unit,
    onAudio: () -> Unit,
    recording: Boolean,
    mediaEnabled: Boolean,
) {
    val state = session?.state
    val span = state?.currentSpanStyle
    Row(modifier.horizontalScroll(rememberScrollState())) {
        @Composable
        fun format(icon: ImageVector, label: String, selected: Boolean = false, enabled: Boolean = state != null,
                   action: (RichTextState) -> Unit) {
            NoteToolButton(icon, label, selected, enabled) {
                state?.let(action)
                focusEditor()
            }
        }
        format(Icons.Outlined.FormatBold, "加粗", span?.fontWeight == FontWeight.Bold) {
            it.toggleSpanStyle(SpanStyle(fontWeight = FontWeight.Bold))
        }
        format(Icons.Outlined.FormatItalic, "斜体", span?.fontStyle == FontStyle.Italic) {
            it.toggleSpanStyle(SpanStyle(fontStyle = FontStyle.Italic))
        }
        format(Icons.Outlined.FormatUnderlined, "下划线", span?.textDecoration?.contains(TextDecoration.Underline) == true) {
            it.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.Underline))
        }
        format(Icons.Outlined.StrikethroughS, "删除线", span?.textDecoration?.contains(TextDecoration.LineThrough) == true) {
            it.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
        }
        format(Icons.Outlined.Title, "标题", state?.currentHeadingStyle?.let { it != HeadingStyle.Normal } == true) {
            it.setHeadingStyle(when (it.currentHeadingStyle) {
                HeadingStyle.Normal -> HeadingStyle.H1
                HeadingStyle.H1 -> HeadingStyle.H2
                else -> HeadingStyle.Normal
            })
        }
        format(Icons.AutoMirrored.Outlined.FormatListBulleted, "无序列表", state?.isUnorderedList == true) { it.toggleUnorderedList() }
        format(Icons.Outlined.FormatListNumbered, "有序列表", state?.isOrderedList == true) { it.toggleOrderedList() }
        format(Icons.Outlined.Checklist, "待办") { it.cycleTodo() }
        format(Icons.AutoMirrored.Outlined.FormatIndentIncrease, "增加缩进", enabled = state != null && (!state.isList || state.canIncreaseListLevel)) {
            if (it.isList) it.increaseListLevel() else it.addTextAtIndex(it.lineStart(), "　")
        }
        format(Icons.AutoMirrored.Outlined.FormatIndentDecrease, "减少缩进",
            enabled = state?.let { if (it.isList) it.canDecreaseListLevel else it.annotatedString.text.getOrNull(it.lineStart()) == '　' } == true) {
            if (it.isList) it.decreaseListLevel() else it.removeTextRange(TextRange(it.lineStart(), it.lineStart() + 1))
        }
        NoteToolButton(Icons.Outlined.Image, "图片", enabled = mediaEnabled, onClick = onImage)
        NoteToolButton(Icons.Outlined.CameraAlt, "拍照", enabled = mediaEnabled, onClick = onCamera)
        NoteToolButton(if (recording) Icons.Outlined.Stop else Icons.Outlined.Mic,
            if (recording) "结束并保存录音" else "开始录音", recording, enabled = recording || mediaEnabled, onClick = onRecord)
        format(Icons.AutoMirrored.Outlined.Undo, "撤销", enabled = state?.history?.canUndo == true) { it.history.undo() }
        format(Icons.AutoMirrored.Outlined.Redo, "重做", enabled = state?.history?.canRedo == true) { it.history.redo() }
        NoteToolButton(Icons.Outlined.AudioFile, "导入音频", enabled = mediaEnabled, onClick = onAudio)
    }
}

@Composable
internal fun NoteToolButton(icon: ImageVector, label: String, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(enabled = enabled, onClick = onClick) {
        Icon(icon, label, tint = when {
            !enabled -> AppColors.TextMuted
            selected -> AppColors.Accent
            else -> AppColors.TextPrimary
        })
    }
}

private fun RichTextState.lineStart(): Int = annotatedString.text.lastIndexOf('\n', selection.min - 1) + 1

private fun RichTextState.cycleTodo() {
    val start = lineStart()
    when {
        annotatedString.text.startsWith("☐ ", start) -> replaceTextRange(TextRange(start, start + 1), "☑")
        annotatedString.text.startsWith("☑ ", start) -> removeTextRange(TextRange(start, start + 2))
        else -> addTextAtIndex(start, "☐ ")
    }
}
@Composable
internal fun NoteTitleEditor(session: NoteEditorSession, modifier: Modifier = Modifier, readOnly: Boolean = false) {
    BasicTextField(value = session.title, onValueChange = { session.title = it }, singleLine = false,
        readOnly = readOnly, modifier = modifier.semantics { contentDescription = "笔记标题" },
        textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold),
        cursorBrush = SolidColor(AppColors.Accent), decorationBox = { field -> Box {
            if (session.title.isEmpty()) Text(if (readOnly) "无标题" else "标题", color = AppColors.TextMuted,
                fontSize = 28.sp, fontWeight = FontWeight.Bold)
            field()
        } })
}
