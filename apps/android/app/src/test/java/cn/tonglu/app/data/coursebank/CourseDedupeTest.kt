package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseDedupeTest {
    @Test fun `重复题只留有答案的`() {
        // 场景：空白版和带答案版里有同一道题（题号、标点不同），只留带答案那道，顺序按第一次出现
        val blank = CourseQuestion("a1", "single", "1.城市地理学的核心研究对象是", listOf("建筑", "系统"))
        val other = CourseQuestion("a2", "judge", "2．遥感是一种非接触探测技术。")
        val answered = CourseQuestion("b1", "single", "（1）城市地理学的核心研究对象是？", listOf("建筑", "系统"), listOf(1))
        val merged = CourseDedupe.merge(CourseBank(emptyList(), listOf(blank, other, answered)))
        assertEquals(listOf(
            CourseQuestion("q1", "single", "（1）城市地理学的核心研究对象是？", listOf("建筑", "系统"), listOf(1)),
            CourseQuestion("q2", "judge", "2．遥感是一种非接触探测技术。"),
        ), merged.questions)
    }
}
