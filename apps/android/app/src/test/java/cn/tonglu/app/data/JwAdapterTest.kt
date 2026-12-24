package cn.tonglu.app.data

import cn.tonglu.app.data.jw.JW_FRAME_SEPARATOR
import cn.tonglu.app.data.jw.JwAdapter
import cn.tonglu.app.data.jw.JwImportPlan
import cn.tonglu.app.data.jw.JwQuestion
import cn.tonglu.app.data.jw.JwScriptSession
import cn.tonglu.app.data.jw.jwAdapterFor
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JwAdapterTest {
    @Test fun `按当前网页选择读取脚本`() {
        // 场景：从统一登录跳进教务后，按实际所在的系统选脚本，而不是按学校填的入口
        assertEquals(JwAdapter.CHAOXING, jwAdapterFor("https://ustl.jw.chaoxing.com/admin/index"))
        assertEquals(JwAdapter.CHAOXING, jwAdapterFor("http://jwgl.dlpu.edu.cn/admin/index", setOf("chaoxing")))
        assertEquals(JwAdapter.ZHENGFANG, jwAdapterFor("https://jxw.sylu.edu.cn/xtgl/index_initMenu.html"))
        assertEquals(JwAdapter.ZHENGFANG, jwAdapterFor("https://zf.lnstzy.cn/jwglxt/xtgl/index_initMenu.html?jsdm=xs"))
        assertEquals(JwAdapter.EAMS, jwAdapterFor("https://mea.lnist.edu.cn/eams/homeExt.action"))
        assertEquals(JwAdapter.WISEDU, jwAdapterFor("https://jw.dlufe.edu.cn/jwapp/sys/wdkb/*default/index.do#/xskcb"))
        assertEquals(JwAdapter.URP, jwAdapterFor("http://zhjw.dufe.edu.cn/student/courseSelect", setOf("urp-table")))
    }

    @Test fun `学校有专门脚本时优先用专门脚本`() {
        // 场景：大连海事也是树维系统，但有本校脚本，用本校的
        assertEquals(JwAdapter.DLMU, jwAdapterFor("http://jw.xpaas.dlmu.edu.cn/eams/homeExt.action"))
        assertEquals(JwAdapter.DLNU, jwAdapterFor("http://jwyd.dlnu.edu.cn/sjd/#/home"))
    }

    @Test fun `认不出的网页交给本机解析`() {
        // 场景：强智、青果或陌生网页，不运行脚本，改为读取网页内容
        assertNull(jwAdapterFor("https://sdjw.syu.edu.cn/jsxsd/xskb/xskb_list.do"))
        assertNull(jwAdapterFor("https://example.com/news"))
        assertNull(jwAdapterFor("about:blank"))
    }

    @Test fun `每个脚本都随安装包提供`() {
        // 场景：没有网络下载脚本这一步，缺文件会让读取直接失败
        JwAdapter.entries.forEach { assertTrue(it.asset, File("src/main/assets/${it.asset}").isFile) }
    }

    @Test fun `课表在子框架里也能读到`() {
        // 场景：强智把课表放在子框架，外层页面没有课程，仍读到课表
        val plan = JwImportPlan("https://jw.example.edu.cn/", "UNKNOWN")
        val html = "<html><body>首页</body></html>" + JW_FRAME_SEPARATOR + jwFixture("qiangzhi.html")
        assertEquals("强智教务 HTML", plan.parse(html).format)
    }

    private val messages = mutableListOf<String>()
    private val replies = mutableListOf<String>()
    private var question: JwQuestion? = null
    private var result: ExternalSchedule? = null
    private var validation = "null"
    private val session = JwScriptSession(
        evaluate = { script, done -> replies += script; done?.invoke(validation) },
        onMessage = { messages += it }, onQuestion = { question = it }, onFinished = { result = it },
    )

    private fun send(action: String, id: String? = null, vararg payload: Pair<String, Any?>) = session.receive(
        JSONObject().put("action", action).put("callbackId", id ?: JSONObject.NULL)
            .put("payload", JSONObject(payload.toMap()).toString()).toString())

    @Test fun `脚本读完后交出课程作息和开学日期`() {
        // 场景：脚本依次交来课程、作息、开学日期并宣布完成，得到一份可预览的课表
        session.start("", "")
        send("saveImportedCourses", "cb_1_1", "coursesJsonString" to
            """[{"name":"高等数学","teacher":"未知","position":"A101","day":1,"startSection":"1","endSection":2,"weeks":[1,3]}]""")
        send("savePresetTimeSlots", "cb_2_1", "timeSlotsJsonString" to
            """[{"number":1,"startTime":"8:00","endTime":"08:45"},{"number":2,"startTime":"08:55","endTime":"09:40"}]""")
        send("saveCourseConfig", "cb_3_1", "configJsonString" to """{"semesterStartDate":"2026-08-31"}""")
        assertNull(result)
        send("notifyTaskCompletion")
        val schedule = requireNotNull(result)
        assertEquals(ParsedCourse("高等数学", null, "A101", 1, 1, 2, 1, 3, listOf(1, 3), source = "school_import"), schedule.courses.single())
        assertEquals(PeriodSlot(1, "08:00", "08:45"), schedule.periods.first())
        assertEquals("2026-08-31", schedule.termStart)
        assertEquals("window._shiguangNativeCallback('cb_1_1', true, true);", replies.first { "cb_1_1" in it })
    }

    @Test fun `没点读取时网页发来的消息不起作用`() {
        // 场景：网页自己调用接口塞课程，用户没点读取，不产生任何结果
        send("showAlert", "cb_1_1", "titleText" to "假弹窗")
        send("saveImportedCourses", "cb_2_1", "coursesJsonString" to "[]")
        send("notifyTaskCompletion")
        assertNull(question); assertNull(result); assertTrue(replies.isEmpty())
    }

    @Test fun `选择学期后把选中的位置告诉脚本`() {
        // 场景：脚本让用户选学期，选第二项，脚本收到 1；取消时收到 null
        session.start("", "")
        send("showSingleSelection", "cb_1_1", "titleText" to "选择学期", "itemsJsonString" to """["秋","春"]""", "defaultSelectedIndex" to 0)
        assertEquals(listOf("秋", "春"), (question as JwQuestion.Choice).items)
        session.choose(1)
        assertNull(question)
        assertEquals("window._shiguangNativeCallback('cb_1_1', true, 1);", replies.last())
        send("showSingleSelection", "cb_2_1", "titleText" to "选择学期", "itemsJsonString" to """["秋"]""")
        session.cancel()
        assertEquals("window._shiguangNativeCallback('cb_2_1', true, null);", replies.last())
    }

    @Test fun `填写的内容没通过脚本检查时留在弹窗`() {
        // 场景：学年填错，脚本返回提示，弹窗不关；改对后继续
        session.start("", "")
        send("showPrompt", "cb_1_1", "titleText" to "学年", "defaultText" to "2026", "validatorJsFunction" to "validateYearInput")
        validation = "\"请输入四位年份\""
        var error: String? = null
        session.submit("20") { error = it }
        assertEquals("请输入四位年份", error); assertNotNull(question)
        validation = "false"
        session.submit("2026") { error = it }
        assertNull(question)
        assertEquals("window._shiguangNativeCallback('cb_1_1', true, \"2026\");", replies.last())
    }

    @Test fun `个别记录有问题时其余课程照常导入`() {
        // 场景：教务里混着考试和缺周次的课，正常课程照样读出来，并说明跳过了什么
        val schedule = ExternalScheduleParser.adapter("""[
            {"name":"英语","teacher":"","position":"待定","day":2,"startSection":3,"endSection":4,"weeks":[2]},
            {"name":"英语_考试","day":2,"weeks":[15],"isCustomTime":true,"customStartTime":"09:00","customEndTime":"11:00"},
            {"name":"体育","day":3,"startSection":1,"endSection":2,"weeks":[]}]""",
            """[{"number":1,"startTime":"08:00","endTime":"08:45"}]""", """{"semesterStartDate":null}""")
        assertEquals("英语", schedule.courses.single().name)
        assertNull(schedule.courses.single().location)
        assertEquals("有 1 条课程信息不完整，没有导入，请对照教务核对。", schedule.warning)
        assertEquals("有 1 条安排没有节次（比如考试），没有导入。", schedule.note)
        assertTrue("作息不够用时沿用当前作息", schedule.periods.isEmpty())
        assertNull(schedule.termStart)
    }

    @Test fun 随包脚本没有行尾空格() {
        // 场景：更新第三方脚本后，发版推公开源码前的空白检查不能被它挡住
        val bad = java.io.File("src/main/assets/jw").listFiles()!!.filter { file ->
            file.readLines().any { it != it.trimEnd() }
        }
        org.junit.Assert.assertEquals(emptyList<String>(), bad.map { it.name })
    }
}
