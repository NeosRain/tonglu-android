package cn.tonglu.app

import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.data.school.activeSchool
import cn.tonglu.app.data.school.featureAvailability
import cn.tonglu.app.data.school.timetableEmptyGuide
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

    @Test fun `没选学校时空课表先请人选学校`() {
        // 场景：未登录也没选学校，空课表主按钮是选择学校，不说学校没接入教务（issue #128）
        val guide = null.timetableEmptyGuide()
        assertEquals("选择学校", guide.main.label)
        assertEquals("选好学校，就能看看能不能从教务导入", guide.hint)
        assertEquals(listOf("手动添加", "从其他课表导入"), guide.others.map { it.label })
    }

    @Test fun `已接入教务的学校主按钮是教务导入`() {
        // 场景：本校已接入教务，空课表主按钮从教务导入（issue #128）
        assertEquals("从教务导入", home.timetableEmptyGuide().main.label)
    }

    @Test fun `没接入教务的学校先用其他课表导入`() {
        // 场景：选了没接入教务的学校，主按钮导入其他课表，另给手动添加和适配入口（issue #128）
        val guide = other.timetableEmptyGuide()
        assertEquals("学校教务还没接入，先用下面的方式添加", guide.hint)
        assertEquals("从其他课表导入", guide.main.label)
        assertEquals(listOf("手动添加", "帮我们适配教务"), guide.others.map { it.label })
    }
}
