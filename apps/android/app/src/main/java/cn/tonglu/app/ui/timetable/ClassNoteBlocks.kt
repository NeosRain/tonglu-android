package cn.tonglu.app.ui

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import java.util.UUID
import java.util.concurrent.TimeUnit

internal sealed interface ClassNoteBlock {
    val id: String

    data class Text(override val id: String, val document: NoteDocument) : ClassNoteBlock
    data class Image(override val id: String, val file: String) : ClassNoteBlock
    data class Audio(override val id: String, val file: String, val label: String = "") : ClassNoteBlock
}

internal val ClassNoteBlock.mediaName: String?
    get() = when (this) {
        is ClassNoteBlock.Text -> null
        is ClassNoteBlock.Image -> file
        is ClassNoteBlock.Audio -> file
    }

internal data class ClassNote(val id: String, val time: Long, val title: String, val blocks: List<ClassNoteBlock>) {
    private val documents get() = blocks.filterIsInstance<ClassNoteBlock.Text>().map { it.document }
    val text get() = documents.joinToString("\n") { it.text }
    val html get() = documents.takeIf { parts -> parts.any { it.html != null } }
        ?.joinToString("") { it.html ?: "<p>${org.jsoup.nodes.Entities.escape(it.text).replace("\n", "<br>")}</p>" }
    val markdown get() = documents.takeIf { parts -> parts.any { it.markdown != null } }
        ?.joinToString("\n\n") { it.markdown ?: it.text }
    val images get() = blocks.filterIsInstance<ClassNoteBlock.Image>().map { it.file }
    val recordings get() = blocks.filterIsInstance<ClassNoteBlock.Audio>().map { it.file }

    fun toJson() = JSONObject().put("id", id).put("time", time).put("title", title)
        .put("blocks", JSONArray(blocks.map { it.toJson() }))

    companion object {
        fun fromJson(row: JSONObject, hasLocalMedia: (String) -> Boolean = { false }): ClassNote = if (row.has("blocks")) {
            ClassNote(row.getString("id"), row.getLong("time"), row.getString("title"),
                row.getJSONArray("blocks").decode(::readNoteBlock))
        } else migrateClassNote(row, hasLocalMedia)
    }
}

private fun ClassNoteBlock.toJson(): JSONObject = JSONObject().put("id", id).apply {
    when (val block = this@toJson) {
        is ClassNoteBlock.Text -> put("type", "text").put("text", block.document.text)
            .putOpt("html", block.document.html).putOpt("markdown", block.document.markdown)
        is ClassNoteBlock.Image -> put("type", "image").put("file", block.file)
        is ClassNoteBlock.Audio -> put("type", "audio").put("file", block.file).put("label", block.label)
    }
}

private fun readNoteBlock(row: JSONObject): ClassNoteBlock {
    val id = row.getString("id")
    return when (row.getString("type")) {
        "text" -> ClassNoteBlock.Text(id, NoteDocument(row.getString("text"), row.optional("html"), row.optional("markdown")))
        "image" -> ClassNoteBlock.Image(id, row.getString("file"))
        "audio" -> ClassNoteBlock.Audio(id, row.getString("file"), row.optString("label"))
        else -> error("无法读取笔记块类型")
    }
}

private fun JSONObject.optional(key: String) = optString(key).takeIf { !isNull(key) && it.isNotBlank() }
private fun <T> JSONArray.decode(read: (JSONObject) -> T) = List(length()) { read(getJSONObject(it)) }
private fun JSONArray.strings() = List(length()) { getString(it) }

private fun migrateClassNote(row: JSONObject, hasLocalMedia: (String) -> Boolean): ClassNote {
    val id = row.getString("id")
    val blocks = mutableListOf<ClassNoteBlock>()
    fun nextId() = "$id-${blocks.size}"
    val images = listOfNotNull(row.optional("image")) + row.optJSONArray("extraImages")?.strings().orEmpty()
    val recordings = listOfNotNull(row.optional("audio")) + row.optJSONArray("extraAudio")?.strings().orEmpty()
    val usedImages = mutableSetOf<String>()
    val usedRecordings = mutableSetOf<String>()
    val original = NoteDocument(row.optString("text"), row.optional("html"), row.optional("markdown"))
    val body = original.html?.let { Jsoup.parseBodyFragment(it).outputSettings(
        org.jsoup.nodes.Document.OutputSettings().prettyPrint(false)
    ).body() }
    val inline = body?.select("img[src], audio[src], audio > source[src]").orEmpty().mapNotNull { source ->
        val src = source.attr("src")
        val file = src.substringAfterLast('/')
        val local = !src.startsWith("//") &&
            (':' !in src || src.startsWith("file:") || src.startsWith("content:")) && hasLocalMedia(file)
        when {
            source.normalName() == "img" && (file in images || local) -> source to file
            source.normalName() != "img" && (file in recordings || local) ->
                (if (source.normalName() == "source") requireNotNull(source.parent()) else source) to file
            else -> null
        }
    }.toMap()
    if (body == null || inline.isEmpty()) {
        if (original.text.isNotEmpty() || original.html != null || original.markdown != null) {
            blocks += ClassNoteBlock.Text(nextId(), original)
        }
    } else {
        val segments = splitLegacyHtml(body, inline)
        var html = StringBuilder()
        fun flushText() {
            if (html.isEmpty()) return
            val markup = html.toString()
            val state = NoteEditorSession(NoteDocument("", markup)).state
            blocks += ClassNoteBlock.Text(nextId(), NoteDocument(state.toText(), markup, state.toMarkdown()))
            html = StringBuilder()
        }
        segments.forEach { segment ->
            when (segment) {
                is LegacyNotePart.Markup -> html.append(segment.value)
                is LegacyNotePart.Media -> {
                    flushText()
                    if (segment.image) {
                        usedImages += segment.file
                        blocks += ClassNoteBlock.Image(nextId(), segment.file)
                    } else {
                        usedRecordings += segment.file
                        blocks += ClassNoteBlock.Audio(nextId(), segment.file)
                    }
                }
            }
        }
        flushText()
    }
    images.filterNot { it in usedImages }.forEach { blocks += ClassNoteBlock.Image(nextId(), it) }
    recordings.filterNot { it in usedRecordings }.forEach { blocks += ClassNoteBlock.Audio(nextId(), it) }
    return ClassNote(id, row.getLong("time"), row.optString("title"), blocks)
}

private sealed interface LegacyNotePart {
    data class Markup(val value: String) : LegacyNotePart
    data class Media(val file: String, val image: Boolean) : LegacyNotePart
}

private fun splitLegacyHtml(node: Node, inline: Map<Element, String>): List<LegacyNotePart> {
    if (node !is Element) return listOf(LegacyNotePart.Markup(node.outerHtml()))
    inline[node]?.let { return listOf(LegacyNotePart.Media(it, node.normalName() == "img")) }
    val parts = node.childNodes().flatMap { splitLegacyHtml(it, inline) }
    if (parts.none { it is LegacyNotePart.Media }) return listOf(LegacyNotePart.Markup(node.outerHtml()))
    if (node.normalName() == "body") return parts
    val openTag = node.shallowClone().outerHtml().substringBeforeLast("</")
    val result = mutableListOf<LegacyNotePart>()
    val html = StringBuilder()
    fun flush() {
        if (html.isNotEmpty()) {
            result += LegacyNotePart.Markup("$openTag$html</${node.tagName()}>")
            html.clear()
        }
    }
    parts.forEach { part ->
        when (part) {
            is LegacyNotePart.Markup -> html.append(part.value)
            is LegacyNotePart.Media -> { flush(); result += part }
        }
    }
    flush()
    return result
}

internal fun List<ClassNoteBlock>.moveNoteBlock(id: String, destination: String): List<ClassNoteBlock> {
    val from = indexOfFirst { it.id == id }
    val to = indexOfFirst { it.id == destination }
    if (from == -1 || to == -1 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

internal data class ClassNoteTrashEntry(
    val id: String,
    val deletedAt: Long,
    val note: ClassNote,
    val block: ClassNoteBlock? = null,
    val previous: String? = null,
    val next: String? = null,
) {
    val media get() = (block?.let(::listOf) ?: note.blocks).mapNotNull { it.mediaName }

    fun toJson() = JSONObject().put("id", id).put("deletedAt", deletedAt).put("note", note.toJson())
        .putOpt("block", block?.toJson()).putOpt("previous", previous).putOpt("next", next)

    companion object {
        fun fromJson(row: JSONObject) = ClassNoteTrashEntry(row.getString("id"), row.getLong("deletedAt"),
            ClassNote.fromJson(row.getJSONObject("note")), row.optJSONObject("block")?.let(::readNoteBlock),
            row.optional("previous"), row.optional("next"))
    }
}

internal val classNoteTrashRetention = TimeUnit.DAYS.toMillis(30)

internal data class ClassNoteCollection(
    val notes: List<ClassNote> = emptyList(),
    val trash: List<ClassNoteTrashEntry> = emptyList(),
    val migratedIds: Set<String> = emptySet(),
    val pendingMediaDeletion: Set<String> = emptySet(),
) {
    fun save(note: ClassNote) = copy(notes = notes.filterNot { it.id == note.id } + note)

    fun deleteNote(noteId: String, now: Long): ClassNoteCollection {
        val note = notes.first { it.id == noteId }
        return copy(notes = notes - note, trash = listOf(ClassNoteTrashEntry(UUID.randomUUID().toString(), now, note)) + trash)
    }

    fun deleteBlock(noteId: String, blockId: String, now: Long): ClassNoteCollection {
        val note = notes.first { it.id == noteId }
        val index = note.blocks.indexOfFirst { it.id == blockId }
        val entry = ClassNoteTrashEntry(UUID.randomUUID().toString(), now, note.copy(blocks = emptyList()),
            note.blocks[index], note.blocks.getOrNull(index - 1)?.id, note.blocks.getOrNull(index + 1)?.id)
        return save(note.copy(blocks = note.blocks.filterNot { it.id == blockId })).copy(trash = listOf(entry) + trash)
    }

    fun restore(entryId: String): ClassNoteCollection {
        val entry = trash.firstOrNull { it.id == entryId } ?: return this
        val wholeNote = trash.firstOrNull { it.note.id == entry.note.id && it.block == null }
        val note = notes.firstOrNull { it.id == entry.note.id } ?: wholeNote?.note ?: entry.note
        val restored = entry.block?.let { block ->
            val previous = note.blocks.indexOfFirst { it.id == entry.previous }
            val next = note.blocks.indexOfFirst { it.id == entry.next }
            val index = when {
                next >= 0 -> next
                previous >= 0 -> previous + 1
                else -> note.blocks.size
            }
            note.copy(blocks = note.blocks.toMutableList().apply { add(index, block) })
        } ?: note
        return save(restored).copy(trash = trash.filterNot { it.id == entryId || it.id == wholeNote?.id })
    }

    fun purge(entryId: String) = purgeEntries(trash.filter { it.id == entryId })
    fun expire(now: Long) = purgeEntries(trash.filter { now - it.deletedAt >= classNoteTrashRetention })

    private fun purgeEntries(entries: List<ClassNoteTrashEntry>): ClassNoteCollection {
        val remaining = trash - entries.toSet()
        val retained = notes.flatMap { note -> note.blocks.mapNotNull { it.mediaName } } + remaining.flatMap { it.media }
        val candidates = pendingMediaDeletion + entries.flatMap { it.media }
        return copy(trash = remaining, pendingMediaDeletion = candidates - retained.toSet())
    }

    fun toJson() = JSONObject().put("notes", JSONArray(notes.map { it.toJson() }))
        .put("trash", JSONArray(trash.map { it.toJson() })).put("migratedIds", JSONArray(migratedIds))
        .put("pendingMediaDeletion", JSONArray(pendingMediaDeletion))

    companion object {
        fun fromJson(row: JSONObject) = ClassNoteCollection(row.getJSONArray("notes").decode(ClassNote::fromJson),
            row.getJSONArray("trash").decode(ClassNoteTrashEntry::fromJson), row.getJSONArray("migratedIds").strings().toSet(),
            row.getJSONArray("pendingMediaDeletion").strings().toSet())
    }
}
