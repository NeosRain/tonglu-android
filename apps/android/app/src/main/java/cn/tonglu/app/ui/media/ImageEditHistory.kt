package cn.tonglu.app.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class ImageEditHistory<T>(initial: T) {
    private var states by mutableStateOf(listOf(initial))
    private var position by mutableIntStateOf(0)

    val current: T get() = states[position]
    val changed: Boolean get() = position > 0
    val canRedo: Boolean get() = position < states.lastIndex

    fun record(state: T) {
        if (state == current) return
        states = states.take(position + 1) + state
        position++
    }

    fun undo() {
        if (changed) position--
    }

    fun redo() {
        if (canRedo) position++
    }
}

internal class ImagePreviewEdits<T> {
    private val histories = mutableStateMapOf<String, ImageEditHistory<T>>()

    operator fun get(id: String): ImageEditHistory<T>? = histories[id]

    fun record(id: String, original: T, edited: T) {
        histories.getOrPut(id) { ImageEditHistory(original) }.record(edited)
    }

    fun changes(ids: List<String>): Map<String, T> = buildMap {
        ids.forEach { id -> histories[id]?.takeIf { it.changed }?.let { put(id, it.current) } }
    }

    fun discard(id: String) { histories.remove(id) }
}

internal enum class ImageEditTool { Preview, Draw, Text, Mosaic, Crop }

internal data class ImageEditMode(val tool: ImageEditTool = ImageEditTool.Preview, val enteringText: Boolean = false) {
    fun select(tool: ImageEditTool): ImageEditMode = when {
        tool == ImageEditTool.Text -> ImageEditMode(tool, enteringText = true)
        this.tool == tool -> ImageEditMode()
        else -> ImageEditMode(tool)
    }

    fun closeText(): ImageEditMode = copy(enteringText = false)
}
