package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class JwParsersTest {
    @Test fun `强智课表解析课名星期节次周次教室`() {
        // 场景：读取含强智字段的课表时，提取课程安排和教室（规格 jw-parsers）
        val course = parse("qiangzhi.html").first()
        assertEquals("离散数学", course.name)
        assertEquals(2, course.weekday)
        assertEquals(3 to 4, course.startPeriod to course.endPeriod)
        assertEquals(listOf(1, 2, 3, 4, 7, 9, 11, 13, 14, 16, 18), course.weeks)
        assertEquals("教学楼A203", course.location)
        assertEquals("教师甲", course.teacher)
    }

    @Test fun `青果课表解析`() {
        // 场景：青果课表有相邻的同名课程时，合并同教室的安排并保留换教室的安排（规格 jw-parsers）
        val courses = parse("qingguo.html")
        assertEquals(listOf(1 to 4, 5 to 6), courses.map { it.startPeriod to it.endPeriod })
        assertEquals(listOf("A201", "A202"), courses.map { it.location })
        assertEquals(3, courses.first().weekday)
        assertEquals(listOf(1, 2, 3), courses.first().weeks)
        assertEquals("教师甲", courses.first().teacher)
    }

    @Test fun `URP课表解析`() {
        // 场景：读取 URP 网页和数据文件时，得到相同的有效课程安排（规格 jw-parsers）
        val html = parse("urp.html").single()
        val json = parse("urp.json").single()
        assertEquals(html, json)
        assertEquals("软件工程", json.name)
        assertEquals("C302", json.location)
        assertEquals("教师甲", json.teacher)
        assertEquals(4, json.weekday)
        assertEquals(3 to 4, json.startPeriod to json.endPeriod)
        assertEquals(listOf(2, 3, 4), json.weeks)
    }

    @Test fun `金智旧版课表解析`() {
        // 场景：读取金智旧版课表的段落结构时，提取课程和上课安排（规格 jw-parsers）
        val course = parse("wisedu-legacy.html").single()
        assertEquals("数据库基础", course.name)
        assertEquals("教师甲", course.teacher)
        assertEquals("机房C2", course.location)
        assertEquals(1, course.weekday)
        assertEquals(1 to 2, course.startPeriod to course.endPeriod)
        assertEquals(listOf(3, 4, 5), course.weeks)
    }

    @Test fun `URP导出保留不连续节次`() {
        // 场景：URP 的小爱兼容导出列出不连续节次时，文件导入只合并相邻节次（规格 jw-parsers）
        val result = ExternalScheduleParser.parse(jwFixture("urp-export.json"))
        assertEquals("URP 教务 JSON", result.format)
        assertEquals(listOf("软件工程", "软件工程"), result.courses.map { it.name })
        assertEquals(listOf(3 to 4, 6 to 6), result.courses.map { it.startPeriod to it.endPeriod })
        assertEquals(listOf(2, 3, 4), result.courses.last().weeks)
    }

    @Test fun `URP明细表保留合并行的课程信息`() {
        // 场景：URP 明细表合并了课程名和教师列时，每条排课仍保留自己的周次和教室（规格 jw-parsers）
        val courses = parse("urp-detail.html")
        assertEquals(listOf("算法设计", "算法设计"), courses.map { it.name })
        assertEquals(listOf("教师甲", "教师甲"), courses.map { it.teacher })
        assertEquals(listOf("教学楼A 201", "教学楼B 303"), courses.map { it.location })
        assertEquals(listOf(1, 4), courses.map { it.weekday })
        assertEquals(listOf(1 to 2, 3 to 4), courses.map { it.startPeriod to it.endPeriod })
        assertEquals(listOf(listOf(2, 4, 6), listOf(1, 3, 5)), courses.map { it.weeks })
    }

    @Test fun `正方旧版课表解析`() {
        // 场景：Table1 中的时间行自带星期、节次和周次时，读取完整上课安排（规格 jw-parsers）
        val course = parse("zhengfang-legacy.html").single()
        assertEquals("大学物理(实验)", course.name)
        assertEquals(5, course.weekday)
        assertEquals(1 to 2, course.startPeriod to course.endPeriod)
        assertEquals(listOf(6, 8, 10), course.weeks)
        assertEquals("实验楼A101", course.location)
        assertEquals("教师甲", course.teacher)
    }

    @Test fun `单双周与不连续周次`() {
        // 场景：周次同时含连续段、独立周和各自的单双周时，按各段的限制取并集（规格 jw-parsers）
        assertEquals(listOf(1, 2, 3, 4, 7, 9, 11, 13, 14, 16, 18), ScheduleParsers.parseWeeks("1-4,7周,9-13周(单),14-18周(双)"))
        assertEquals(listOf(1, 3, 5, 7, 9, 11), ScheduleParsers.parseWeeks("1-5,7-11周(单)"))
    }

    @Test fun `同一格多门课拆分`() {
        // 场景：两门课共用强智表格的一个合并单元格时，各自保留课程名和周次（规格 jw-parsers）
        val courses = parse("qiangzhi.html")
        assertEquals(listOf("离散数学", "程序设计(实验)"), courses.map { it.name })
        assertEquals(listOf(2, 4, 6), courses.last().weeks)
        assertEquals("实验楼B102", courses.last().location)
    }

    @Test fun `强智行标题写大节时按格子里的节次`() {
        // 场景：第一列写「第一大节」，节次写在格子的「1-16(周)[01-02节]」里，课程不能整行丢掉（issue #172）
        val html = """<table id="kbtable"><tr><th></th><th>星期一</th><th>星期二</th><th>星期三</th></tr>
            <tr><th>第一大节</th><td><div class="kbcontent">大学物理<br/><font title="老师">孙老师</font><br/><font title="周次(节次)">1-16(周)[01-02节]</font><br/><font title="教室">教学楼 201</font><br/></div></td>
            <td><div class="kbcontent">&nbsp;</div></td><td><div class="kbcontent">&nbsp;</div></td></tr></table>"""
        val course = ScheduleParsers.parseAuto(html).courses.single()
        assertEquals("大学物理", course.name)
        assertEquals(1, course.weekday)
        assertEquals(1 to 2, course.startPeriod to course.endPeriod)
        assertEquals((1..16).toList(), course.weeks)
        assertEquals("教学楼 201", course.location)
    }

    private fun parse(file: String) = ScheduleParsers.parseAuto(jwFixture(file)).courses
}

internal fun jwFixture(name: String): String =
    checkNotNull(JwParsersTest::class.java.getResource("/jw/$name")).readText()
