package cn.tonglu.app.ui.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/** 设置里当前打开的分类页。课表外观是「外观与动画」的下一层，只能跟着它开关。 */
internal class SettingsNavigation(page: String? = null, timetableAppearance: Boolean = false) {
    var page by mutableStateOf(page)
        private set
    var timetableAppearance by mutableStateOf(timetableAppearance && page == APPEARANCE)
        private set

    fun open(title: String) { if (page == null) page = title }
    fun close() { page = null; timetableAppearance = false }
    fun openTimetableAppearance() { timetableAppearance = page == APPEARANCE }
    fun closeTimetableAppearance() { timetableAppearance = false }

    companion object {
        const val APPEARANCE = "外观与动画"
        val Saver = listSaver<SettingsNavigation, Any?>(
            save = { listOf(it.page, it.timetableAppearance) },
            restore = { SettingsNavigation(it[0] as String?, it[1] as Boolean) },
        )
    }
}
