package cn.tonglu.app

import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.data.school.activeSchool
import cn.tonglu.app.data.school.featureAvailability
import cn.tonglu.app.data.school.timetableFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SchoolFeatureTest {
    private val home = SchoolInfo("home", "辽东学院", "丹东", features = listOf("jw", "score", "classroom", "map", "site"))
    private val other = SchoolInfo("other", "测试学校", "沈阳", features = emptyList())

    @Test fun `未开通功能显示即将支持`() {
        // 场景：当前学校未开通校园地图，入口显示即将支持并可打开适配表单。
        val status = other.featureAvailability(SchoolFeature.MAP)
        assertEquals("即将支持", status.label)
        assertFalse(status.canOpen)
    }

    @Test fun `已开通功能正常进入`() {
        // 场景：本校已开通空教室，入口保留原来的功能且没有状态提示。
        val status = home.featureAvailability(SchoolFeature.CLASSROOM)
        assertTrue(status.canOpen)
        assertNull(status.label)
    }

    @Test fun `逛别校按那所学校判断`() {
        // 场景：从已开通校园网站的本校切到未开通的学校，再返回本校，入口随当前学校变化。
        assertFalse(activeSchool(home, other).featureAvailability(SchoolFeature.SITE).canOpen)
        assertTrue(activeSchool(home, null).featureAvailability(SchoolFeature.SITE).canOpen)
    }

    @Test fun `没有教务时课表卡片显示手动和WakeUp入口`() {
        // 场景：当前学校没有教务导入，首页课表提供两个本机入口和适配链接。
        val fallback = requireNotNull(other.timetableFallback())
        assertEquals("手动添加", fallback.manualLabel)
        assertEquals("从 WakeUp 导入", fallback.wakeUpLabel)
        assertEquals("你们学校还没接入教务，帮我们适配 →", fallback.requestLabel)
        assertNull(home.timetableFallback())
    }
}
