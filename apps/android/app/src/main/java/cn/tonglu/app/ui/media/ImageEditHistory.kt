package cn.tonglu.app.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
