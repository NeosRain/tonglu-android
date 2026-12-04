package cn.tonglu.app.ui.profile

import androidx.compose.runtime.mutableStateListOf
import cn.tonglu.app.data.PublicProfileDto

internal sealed interface ProfileDestination {
    val id: String

    data class Public(override val id: String, val section: ProfileSection? = null) : ProfileDestination
    data class Edit(override val id: String, val updateSource: ((PublicProfileDto) -> Unit)? = null) : ProfileDestination
}

internal class ProfileBackStack {
    private val pages = mutableStateListOf<ProfileDestination>()
    val destinations: List<ProfileDestination> get() = pages

    fun openProfile(id: String, section: ProfileSection? = null) {
        if (pages.lastOrNull()?.id != id) pages.add(ProfileDestination.Public(id, section))
    }

    fun openEditor(id: String, updateSource: ((PublicProfileDto) -> Unit)? = null) {
        if (pages.lastOrNull() !is ProfileDestination.Edit) pages.add(ProfileDestination.Edit(id, updateSource))
    }

    fun close(destination: ProfileDestination) {
        if (pages.lastOrNull() == destination) pages.removeAt(pages.lastIndex)
    }
}
