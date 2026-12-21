package cn.tonglu.app.data.coursebank

object CourseNameMatch {
    private val year = Regex("""(?:19|20)\d{2}年?""")
    private val brackets = Regex("""[（(【\[][^）)】\]]*[）)】\]]""")
    private val suffix = Regex("""(?:全章节练习|复习题库|复习题|练习题?|题库|背诵版|带?答案版|空白版|空白自测版|答案补全版|[\s_\-])+$""")

    private fun clean(name: String) = name.replace(year, "").replace(brackets, "").replace(suffix, "").trim()

    fun resolve(folder: String, fileNames: List<String>, timetable: List<String>): String {
        val files = fileNames.map { it.substringAfterLast('/').substringBeforeLast('.') }
        val sources = (listOf(folder) + files).map(::courseKeyOf).filter(String::isNotEmpty)
        val cleaned = sources.map(::clean).filter(String::isNotEmpty)
        val courses = timetable.filter(String::isNotBlank).sortedByDescending { it.length }
        courses.firstOrNull { courseKeyOf(it) in sources }?.let { return it }
        // 先用完整课名，避免清理括号时混淆上下册。
        courses.firstOrNull { course -> sources.any { courseKeyOf(course) in it } }?.let { return it }
        courses.firstOrNull { clean(courseKeyOf(it)) in cleaned }?.let { return it }
        courses.firstOrNull { course -> sources.any { it in courseKeyOf(course) } }?.let { return it }
        val prefix = files.map(::clean).reduceOrNull { a, b -> a.commonPrefixWith(b) }.orEmpty().trim()
        return prefix.takeIf { it.isNotEmpty() && it.length >= folder.length } ?: folder
    }
}
