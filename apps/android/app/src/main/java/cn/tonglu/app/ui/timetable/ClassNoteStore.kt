package cn.tonglu.app.ui

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.storage.storageChildren
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Same subject/teacher can occupy several timetable cells with different imported IDs. */
internal fun classNoteCourseKey(course: CourseDto): String =
    "${course.name.trim().lowercase(Locale.ROOT)}\u0000${course.teacher.orEmpty().trim().lowercase(Locale.ROOT)}"

private fun noteHash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).take(12).joinToString("") { "%02x".format(it) }

internal class ClassNoteStore(context: Context, course: CourseDto, relatedCourses: List<CourseDto>) {
    private val root = notesRoot(context).apply { mkdirs() }
    private val prefix = noteHash("course:${classNoteCourseKey(course)}")
    private val legacyPrefixes = (relatedCourses.filter { classNoteCourseKey(it) == classNoteCourseKey(course) } + course)
        .map { noteHash(it.id) }.toSet()
    private val readablePrefixes = legacyPrefixes + prefix
    private val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    private val resumeFile = File(root, "$prefix.resume")
    private val data = AtomicFile(File(root, "$prefix.blocks"))

    fun media(ext: String) = File(root, "$prefix-$day-${UUID.randomUUID()}.$ext")
    fun recordingRecoveryFile() = File(root, "$prefix.recording-ready")
    fun mediaFile(name: String): File = File(root, name).also {
        require(name == it.name && !name.contains('\\') && it.canonicalFile.parentFile == root.canonicalFile) {
            "附件路径不属于此笔记目录"
        }
    }

    private fun draftFiles() = root.listFiles().orEmpty()
        .filter { file -> file.extension == "draft" && readablePrefixes.any { file.name.startsWith("$it-") } }
        .sortedByDescending { it.lastModified() }

    fun readDraft(): String = draftFiles().asSequence().map(File::readText)
        .firstOrNull(String::isNotBlank).orEmpty()

    fun clearDraft(migrated: String) {
        if (migrated.isEmpty()) return
        draftFiles().filter { it.readText() == migrated }.forEach { check(it.delete()) { "清理草稿失败" } }
    }

    fun takeResumeId(): String? = if (resumeFile.exists()) {
        resumeFile.readText().also { check(resumeFile.delete()) { "清理编辑位置失败" } }
    } else null

    fun checkpoint(id: String?) {
        if (id == null) check(!resumeFile.exists() || resumeFile.delete()) { "清理编辑位置失败" }
        else AtomicFile(resumeFile).writeText(id)
    }

    fun update(transform: (ClassNoteCollection) -> ClassNoteCollection): ClassNoteCollection = synchronized(lock) {
        val before = readData()
        val after = transform(before)
        if (after != before) data.writeText(after.toJson().toString())
        after
    }

    fun cleanExpired(now: Long): ClassNoteCollection {
        val expired = update { it.expire(now) }
        if (expired.pendingMediaDeletion.isEmpty()) return expired
        return update { collection ->
            val removed = collection.pendingMediaDeletion.filter { name ->
                // Only unlink media owned by this course.
                if (readablePrefixes.none { name.startsWith("$it-") }) return@filter true
                val file = mediaFile(name)
                (!file.exists() || file.delete()).also { deleted ->
                    if (!deleted) Log.w("ClassNotes", "回收站附件未能清理，下次重试")
                }
            }
            collection.copy(pendingMediaDeletion = collection.pendingMediaDeletion - removed.toSet())
        }
    }

    private fun readData(): ClassNoteCollection {
        val stored = try {
            data.openRead().bufferedReader().use { ClassNoteCollection.fromJson(JSONObject(it.readText())) }
        } catch (missing: FileNotFoundException) {
            if (data.baseFile.exists()) throw missing
            ClassNoteCollection()
        }
        val files = legacyFiles()
        val legacy = legacyNotes(files, stored.migratedIds)
        val migrated = if (legacy.isEmpty()) stored else {
            stored.copy(notes = stored.notes + legacy, migratedIds = stored.migratedIds + legacy.map { it.id })
                .also {
                    val json = it.toJson().toString()
                    data.writeText(json)
                    check(data.openRead().bufferedReader().use { input -> input.readText() } == json) { "迁移后的笔记无法确认" }
                }
        }
        files.forEach { file ->
            if (!file.delete()) Log.w("ClassNotes", "旧笔记文件未能清理，下次重试")
        }
        return migrated
    }

    private fun legacyFiles(): List<File> = root.listFiles().orEmpty()
        .filter { file -> file.extension == "json" && readablePrefixes.any { file.name.startsWith("$it-") } }
        .sortedWith(compareBy<File> { !it.name.startsWith("$prefix-") }.thenBy { it.name })

    private fun legacyNotes(files: List<File>, migrated: Set<String>): List<ClassNote> =
        files.flatMap { file ->
            val rows = JSONArray(file.readText())
            (0 until rows.length()).map(rows::getJSONObject)
        }
        .filterNot { it.getString("id") in migrated }
        .distinctBy { it.getString("id") }
        .map { row ->
            ClassNote.fromJson(row) { name ->
                readablePrefixes.any { name.startsWith("$it-") } && mediaFile(name).isFile
            }
        }

    companion object {
        private val lock = Any()
        private val mediaExtensions = setOf("image", "audio", "jpg", "m4a")
        private fun notesRoot(context: Context) = File(context.filesDir, "class-notes")

        fun attachmentBytes(context: Context): Long = notesRoot(context).storageChildren()
            .filter { it.isFile && it.extension in mediaExtensions }.sumOf(File::length)
    }
}

private fun AtomicFile.writeText(value: String) {
    val output = startWrite()
    try {
        output.write(value.toByteArray(Charsets.UTF_8))
        finishWrite(output)
    } catch (error: Exception) {
        failWrite(output)
        throw error
    }
}
