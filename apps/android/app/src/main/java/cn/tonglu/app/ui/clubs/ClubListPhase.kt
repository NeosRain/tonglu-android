package cn.tonglu.app.ui.clubs

import cn.tonglu.app.data.club.ClubUiState

internal enum class ClubListPhase { Loading, Failed, Empty, NoMatch, Content }

internal fun clubListPhase(state: ClubUiState, hasMatches: Boolean, requested: Boolean): ClubListPhase = when {
    hasMatches -> ClubListPhase.Content
    state.clubs.isNotEmpty() -> ClubListPhase.NoMatch
    !requested || state.clubsLoading -> ClubListPhase.Loading
    state.clubsError != null -> ClubListPhase.Failed
    else -> ClubListPhase.Empty
}
