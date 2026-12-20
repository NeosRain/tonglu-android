package cn.tonglu.app.data.coursebank

internal data class LastPractice(
    val bankId: String, val course: String, val number: Int, val total: Int, val time: Long,
) {
    val position get() = "$number/$total"
    val startIndex get() = number - 1
    fun available(downloaded: Set<String>) = takeIf { bankId in downloaded }
}
