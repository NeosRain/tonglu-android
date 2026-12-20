package cn.tonglu.app.data.coursebank

import com.google.gson.Gson
import org.junit.Assert.*
import org.junit.Test

class LastPracticeTest {
    @Test
    fun `记下题号并可继续`() {
        // 场景：第 34 题退出，恢复时定位原题，题库删除后不展示。
        val progress = LastPractice("b", "马原", 34, 86, 1000L)
        val json = Gson().toJson(progress)
        val restored = Gson().fromJson(json, LastPractice::class.java)
        assertEquals("34/86", restored.available(setOf("b"))?.position)
        assertEquals(33, restored.startIndex)
        assertNull(restored.available(setOf("other")))
    }
}
