package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseKindTest {
    @Test fun 只有主观题算名词解释() {
        // 场景：同一前缀出现在选择和主观题，只有主观题单列（issue #169）
        val q = CourseQuestion("q", "single", "解释名词、都市区")
        assertEquals("single", q.kind)
        assertEquals("term", q.copy(type = "open").kind)
        assertEquals("term", q.copy(type = "essay", prompt = "名词解释：都市区").kind)
        assertEquals("short", q.copy(type = "short", prompt = "请举例说明名词解释").kind)
    }

}
