package cn.tonglu.app.ui.learning

internal data class LibraryDestination(val path: List<String> = emptyList(), val tab: Int = 0) {
    fun enter(sectionId: String) = LibraryDestination(path + sectionId)
    fun jump(depth: Int) = copy(path = path.take(depth))
}
