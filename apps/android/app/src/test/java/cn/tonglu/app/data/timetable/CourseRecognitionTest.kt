package cn.tonglu.app.data.timetable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseRecognitionTest {
    @Test fun extractsCommonChineseCourseFields() {
        val draft = parseCourseText("概率论与数理统计 周四 1-2节 1-16周 教学楼A408 何丽老师")
        assertEquals("概率论与数理统计", draft.name)
        assertEquals(4, draft.weekday)
        assertEquals(1, draft.startPeriod)
        assertEquals(2, draft.endPeriod)
        assertEquals(1, draft.startWeek)
        assertEquals(16, draft.endWeek)
        assertEquals("教学楼A408", draft.location)
        assertEquals("何丽", draft.teacher)
    }

    @Test fun extractsSpokenChinesePeriodsAndOddWeeks() {
        val draft = parseCourseText("大学物理 星期二 第三到第四节 单周")
        assertEquals("大学物理", draft.name)
        assertEquals(2, draft.weekday)
        assertEquals(3, draft.startPeriod)
        assertEquals(4, draft.endPeriod)
        assertEquals("ODD", draft.weekMode)
    }

    @Test fun doesNotInventUnknownFields() {
        val draft = parseCourseText("下周找老师确认教室")
        assertNull(draft.name)
        assertNull(draft.weekday)
        assertNull(draft.startPeriod)
        assertNull(draft.location)
        assertNull(draft.teacher)
    }

    @Test fun extractsUnpunctuatedMandarinCourse() {
        val draft = parseCourseText("高等数学星期三第三到四节一到十六周在七教三零二王建国老师")
        assertDraft(draft, "高等数学", 3, 3..4, 1..16, "七教302", "王建国")
    }

    @Test fun leavesUnrecognizedWeekdayBlank() {
        val draft = parseCourseText("高到数学精七三第三到四节一到十六周在七教三零二王建博老师")
        assertTrue(draft.name.orEmpty().startsWith("高到数学"))
        assertDraft(draft.copy(name = null), null, null, 3..4, 1..16, "七教302", "王建博")
    }

    @Test fun extractsAdjacentPeriodsAndRoomWithLetter() {
        val draft = parseCourseText("大学英语周五第一二节单周教学楼A三零五")
        assertDraft(draft, "大学英语", 5, 1..2, location = "教学楼A305", mode = "ODD")
    }

    @Test fun correctsFridayHomophone() {
        val draft = parseCourseText("大学英语宙五第一二节单周")
        assertDraft(draft, "大学英语", 5, 1..2, mode = "ODD")
    }

    @Test fun correctsOddWeekAndParsesRoomInHundreds() {
        val draft = parseCourseText("大学英语周五第一二节单州教学楼三百零五")
        assertDraft(draft, "大学英语", 5, 1..2, location = "教学楼305", mode = "ODD")
    }

    @Test fun correctsEvenWeekHomophone() {
        val draft = parseCourseText("马克思主义基本原理周四七八节三到十五周双洲二教一零六刘老师")
        assertDraft(draft, "马克思主义基本原理", 4, 7..8, 3..15, "二教106", "刘老师", "EVEN")
    }

    @Test fun extractsAfternoonPeriodsWithoutChangingPeriodNumbers() {
        val draft = parseCourseText("线性代数每周二下午五六节二至十八周地点是综合楼四一二")
        assertDraft(draft, "线性代数", 2, 5..6, 2..18, "综合楼412")
    }

    @Test fun separatesOneCharacterSurnameFromRoomNumber() {
        val draft = parseCourseText("马克思主义基本原理周四七八节三到十五周双周二教一零六刘老师")
        assertDraft(draft, "马克思主义基本原理", 4, 7..8, 3..15, "二教106", "刘老师", "EVEN")
    }

    @Test fun expandsFirstDoublePeriodAndRecognizesGym() {
        val draft = parseCourseText("体育礼拜一上午第一大节在体育馆")
        assertDraft(draft, "体育", 1, 1..2, location = "体育馆")
    }

    @Test fun removesSpokenPrefixAndSplitsTwoTeens() {
        val draft = parseCourseText("我要加一门课程是数据结构周日晚上十一十二节")
        assertDraft(draft, "数据结构", 7, 11..12)
    }

    @Test fun acceptsMixedChineseAndArabicTimeNotation() {
        val draft = parseCourseText("概率论星期天九到十节第1-8周")
        assertDraft(draft, "概率论", 7, 9..10, 1..8)
    }

    @Test fun acceptsWrittenRoomLabel() {
        val draft = parseCourseText("毛概 周二 3-4节 1-16周 教室：三教201")
        assertDraft(draft, "毛概", 2, 3..4, 1..16, "三教201")
    }

    @Test fun extractsExplicitLocationWithoutABuildingAndRoomNumber() {
        val draft = parseCourseText("实验课星期六第三节在创新中心")
        assertDraft(draft, "实验课", 6, 3..3, location = "创新中心")
    }

    @Test fun separatesWeekdayFromAdjacentPeriods() {
        val draft = parseCourseText("高数，周三三四节，一到十六周，七教302，王老师")
        assertDraft(draft, "高数", 3, 3..4, 1..16, "七教302", "王老师")
    }

    @Test fun handlesMisheardWeekdayAndExplicitTeacher() {
        val draft = parseCourseText("课程名称：线代星器二第二大节第二至十八周老师是张三")
        assertDraft(draft, "线代", 2, 3..4, 2..18, teacher = "张三")
    }

    @Test fun leavesAmbiguousUnseparatedLocationAndTeacherBlank() {
        val draft = parseCourseText("高数周二三四节在机房王老师")
        assertDraft(draft, "高数", 2, 3..4)
    }

    private fun assertDraft(
        draft: CourseRecognitionDraft,
        name: String?,
        weekday: Int?,
        periods: IntRange,
        weeks: IntRange? = null,
        location: String? = null,
        teacher: String? = null,
        mode: String? = null,
    ) {
        assertEquals(CourseRecognitionDraft(
            name = name, weekday = weekday, startPeriod = periods.first, endPeriod = periods.last,
            startWeek = weeks?.first, endWeek = weeks?.last, location = location, teacher = teacher, weekMode = mode,
        ), draft.copy(sourceText = ""))
    }
}
