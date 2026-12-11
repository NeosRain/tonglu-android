package cn.tonglu.app.ui.clubs

import cn.tonglu.app.data.club.ClubUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class ClubListPhaseTest {
    @Test fun `test 首次请求在途显示加载而不是空态`() {
        // 场景：首次请求在途且社团列表为空，社团页应显示加载（issue #009）
        val state = ClubUiState(clubsLoading = true)

        assertEquals(ClubListPhase.Loading, clubListPhase(state, hasMatches = false, requested = true))
    }

    @Test fun `test 失败且无旧数据显示失败`() {
        // 场景：列表请求失败且没有旧数据，社团页显示失败和重试入口（issue #009）
        val state = ClubUiState(clubsError = "暂时无法连接服务器")

        assertEquals(ClubListPhase.Failed, clubListPhase(state, hasMatches = false, requested = true))
    }

    @Test fun `test 成功且为空显示空态`() {
        // 场景：列表请求成功但服务端返回空列表，社团页显示空态（issue #009）
        assertEquals(ClubListPhase.Empty, clubListPhase(ClubUiState(), hasMatches = false, requested = true))
    }
}
