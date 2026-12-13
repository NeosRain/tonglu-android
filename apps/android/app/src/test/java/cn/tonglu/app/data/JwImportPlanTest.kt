package cn.tonglu.app.data

import cn.tonglu.app.data.jw.JwImportPlan
import cn.tonglu.app.data.school.SchoolInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class JwImportPlanTest {
    @Test fun `学校已知教务类型时直接用对应解析器`() {
        // 场景：学校配置青果教务和官方地址时，按该配置读取网页（规格 jw-parsers）
        val school = SchoolInfo("fixture", "测试学校", "测试城市", jwUrl = "https://jw.example.edu.cn/", jwSystem = "KINGOSOFT")
        val plan = JwImportPlan(requireNotNull(school.jwUrl), school.jwSystem)
        assertEquals("https://jw.example.edu.cn/", plan.url)
        val result = plan.parse(jwFixture("qingguo.html").replace("class=\"kbtable\"", ""))
        assertEquals("青果教务 HTML", result.format)
        assertEquals(listOf("A201", "A202"), result.courses.map { it.location })
        assertEquals("school_import", result.courses.first().source)
    }

    @Test fun `学校未知教务类型时自动识别`() {
        // 场景：学校已有官方地址但教务类型未知时，按网页特征选择解析器（规格 jw-parsers）
        val plan = JwImportPlan("https://jw.example.edu.cn/", "UNKNOWN")
        assertEquals("强智教务 HTML", plan.parse(jwFixture("qiangzhi.html")).format)
    }

    @Test fun `学校已知教务类型时拒绝其他格式网页`() {
        // 场景：配置为旧版正方的学校打开了另一种课表时，提示核对网页（规格 jw-parsers）
        val plan = JwImportPlan("https://jw.example.edu.cn/", "ZHENGFANG_OLD")
        val error = assertThrows(IllegalArgumentException::class.java) {
            plan.parse(jwFixture("qingguo.html"))
        }
        assertEquals("未识别到正方旧版 HTML 课程，请打开学校教务的课表查询页面。", error.message)
    }

    @Test fun `从浏览器读取直接展示的URP数据`() {
        // 场景：浏览器把 URP 导出数据展示为 pre 标签时，读取其中的 JSON 课表（规格 jw-parsers）
        val plan = JwImportPlan("https://jw.example.edu.cn/", "URP")
        val result = plan.parse("<html><body><pre>${jwFixture("urp.json")}</pre></body></html>")
        assertEquals("URP 教务 JSON", result.format)
        assertEquals("软件工程", result.courses.single().name)
    }
}
