package cn.tonglu.app.ui.school

import android.content.Context
import cn.tonglu.app.data.school.SchoolAssignment
import cn.tonglu.app.data.school.SchoolCampus
import cn.tonglu.app.data.school.SchoolInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class GuestSchoolTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("guest-school", Context.MODE_PRIVATE)
    private val liaodong = SchoolInfo("ldxy", "辽东学院", "丹东", campuses = listOf(SchoolCampus("a", "金山校区")))

    @Test fun 没登录时选的学校重启后还在() {
        // 场景：没登录选了辽东学院，重启 App，首页和社区仍是辽东学院（issue #164）
        SchoolNavigation(prefs, "@local").visit(liaodong)
        val restarted = SchoolNavigation(prefs, "@local")
        assertEquals(liaodong, restarted.school)
        restarted.applyAssignment(SchoolAssignment())
        assertEquals("辽东学院", restarted.school?.name)
    }

    @Test fun 没登录时不把自己选的学校当成别校() {
        // 场景：没登录选了辽东学院，打开社区，不提示「只能在本校发帖」（issue #164）
        val nav = SchoolNavigation(prefs, "@local")
        nav.applyAssignment(SchoolAssignment())
        nav.visit(liaodong)
        assertNull(nav.postRestriction)
    }

    @Test fun 登录后逛别的学校重启回到本校() {
        // 场景：登录的同学逛别的学校，重启 App，回到自己的学校（issue #164）
        SchoolNavigation(prefs, "u1").visit(liaodong)
        val restarted = SchoolNavigation(prefs, "u1")
        assertNull(restarted.school)
        restarted.applyAssignment(SchoolAssignment(SchoolInfo("asnu", "鞍山师范学院", "鞍山")))
        assertEquals("鞍山师范学院", restarted.school?.name)
        restarted.visit(liaodong)
        assertEquals("只能在本校发帖", restarted.postRestriction)
    }
}
