package cn.tonglu.app.data.coursebank

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

class CourseBankPublishTest {
    @Test fun `发布前置条件`() {
        // 场景：校对页有一道缺答案的待确认题、或没勾版权声明时不能发布；两项都满足才放行
        val ready = DraftQuestion.of(CourseQuestion(
            id = "q1", type = "single", prompt = "事物发展的根本原因在于",
            options = listOf("外部矛盾", "内部矛盾"), choices = listOf(1),
        ))
        val pending = DraftQuestion.of(CourseQuestion(
            id = "q2", type = "single", prompt = "两点论和重点论的统一是",
            options = listOf("唯物论", "辩证法"),
        ))
        val form = PublishForm(courseName = "马原", title = "第三章练习", description = "", copyrightAgreed = true)

        assertEquals(listOf("还有 1 道题待确认"), CourseBankPublish.blockers(listOf(ready, pending), form))
        assertEquals(listOf("请勾选「我确认有权分享这些内容」"),
            CourseBankPublish.blockers(listOf(ready), form.copy(copyrightAgreed = false)))
        assertEquals(emptyList<String>(), CourseBankPublish.blockers(listOf(ready), form))
    }

    @Test fun `只有无待确认的课能一键发布`() {
        // 场景：三门课转完：遥感无待确认、计量有 3 题待确认、城市地理转换失败，一键发布只包含遥感
        val rows = listOf(
            CourseImportRow("遥感", "410 题 · 可发布", running = false, count = 410),
            CourseImportRow("计量", "120 题 · 3 题待确认", running = false, count = 120, pending = 3),
            CourseImportRow("城市地理", "转换失败", running = false, failed = true),
        )
        assertEquals(listOf("遥感"), cn.tonglu.app.ui.learning.publishableCourses(rows).map { it.course })
    }

    @Test fun `旧草稿没有对照结果也能打开`() {
        // 场景：升级前保存的草稿没有 doubts 字段，读取后按空对照结果正常打开（issue #184）
        val old = """{"form":{"courseName":"地理","title":"期末","description":"","copyrightAgreed":false},"bank":{"materials":[],"questions":[{"id":"q1","type":"judge","prompt":"甲","judge":true}]}}"""
        val draft = Gson().fromJson(old, LocalDraft::class.java)
        assertEquals("地理", draft.form.courseName)
        assertEquals(emptyMap<String, Doubt>(), draft.doubts)
    }
}
