package cn.tonglu.app.data.coursebank

enum class ImportKind { TEXT, DOCX, EXCEL }

data class ImportFile(val path: String, val kind: ImportKind)
data class ImportCourse(val name: String, val files: List<ImportFile>)
data class ImportPlan(val courses: List<ImportCourse>, val skipped: List<String>)

/** 把选中的文件（压缩包已展开成相对路径）分成「一门课一组」。只看路径，不读内容。 */
object CourseImportPlan {
    const val UNSUPPORTED = "只支持 Word(.docx)、TXT、Markdown、zip、7z 和本 App 导出的 Excel"

    private fun extension(name: String) = name.substringAfterLast('/').substringAfterLast('.', "").lowercase()

    fun isArchive(name: String) = extension(name) in setOf("zip", "7z")

    fun kindOf(name: String): ImportKind? = when (extension(name)) {
        "docx" -> ImportKind.DOCX
        "txt", "md", "markdown" -> ImportKind.TEXT
        "xlsx" -> ImportKind.EXCEL
        else -> null
    }

    /** 系统和 Office 留下的杂文件，直接忽略，不算「跳过」。 */
    private fun junk(path: String) = path.split('/').any { it == "__MACOSX" || it.startsWith("._") } ||
        path.substringAfterLast('/').let { it.startsWith("~$") || it == ".DS_Store" || it == "Thumbs.db" }

    fun plan(paths: List<String>, timetable: List<String> = emptyList()): ImportPlan {
        val groups = linkedMapOf<String, Pair<String, MutableList<ImportFile>>>()
        val skipped = mutableListOf<String>()
        for (raw in paths) {
            val path = raw.replace('\\', '/').trim('/')
            if (path.isEmpty() || junk(path)) continue
            val kind = kindOf(path)
            if (kind == null) {
                skipped += path.substringAfterLast('/')
                continue
            }
            val name = if ('/' in path) path.substringBefore('/')
                else path.substringBeforeLast('.')
            if (name.isBlank()) continue
            groups.getOrPut(courseKeyOf(name)) { name to mutableListOf() }.second += ImportFile(path, kind)
        }
        val courses = groups.values.map { (folder, files) ->
            ImportCourse(CourseNameMatch.resolve(folder, files.map { it.path }, timetable), files)
        }
        return ImportPlan(courses.groupBy { courseKeyOf(it.name) }.values.map { same ->
            ImportCourse(same.first().name, same.flatMap { it.files })
        }, skipped)
    }
}
