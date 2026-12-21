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

    @Test fun `合并同名概念并区分不同术语`() {
        // 场景：多文件概念编号重叠，相同术语只留首条，不同术语有独立编号（issue #082）
        val first = CourseConcept("c1", "遥感", "非接触探测")
        val bank = CourseBank(emptyList(), emptyList(), concepts = listOf(first,
            first.copy(definition = "重复"), CourseConcept("c1", "平台", "运载工具")))
        assertEquals(listOf(first, CourseConcept("c2", "平台", "运载工具")), CourseDedupe.merge(bank).concepts)
    }

    @Test fun `旧题库读取时概念默认为空`() {
        // 场景：升级前保存的题库没有概念字段，读取时仍可使用题目闪卡（issue #082）
        val old = com.google.gson.Gson().fromJson("""{"format":2,"materials":[],"questions":[]}""", CourseBank::class.java)
        assertEquals(emptyList<CourseConcept>(), old.concepts)
    }
}
