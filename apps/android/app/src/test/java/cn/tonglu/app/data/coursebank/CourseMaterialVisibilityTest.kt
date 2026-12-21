package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseMaterialVisibilityTest {
    private val q = CourseQuestion("q1", "short", "何地", materialId = "m1")
    private val material = CourseMaterial("m1", "案例甲")

    @Test fun `单独一题的材料不显示`() {
        // 场景：两题引用不同材料，单题独占的材料不显示（issue #081）
        val bank = CourseBank(listOf(material), listOf(q, q.copy(id = "q2", materialId = "m2")))
        assertEquals(null, visibleMaterial(bank, q))
    }

    @Test fun `共用材料按当前题引用显示`() {
        // 场景：两题共读一个案例，取题目指向的材料（issue #081）
        val bank = CourseBank(listOf(CourseMaterial("m2", "乙"), material), listOf(q, q.copy(id = "q2")))
        assertEquals(material, visibleMaterial(bank, q))
    }
}
