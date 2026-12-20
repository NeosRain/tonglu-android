package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class CourseKeyTest {
    @Test fun `全角括号空格归一`() {
        // 场景：同一门课被写成「马原（下）」和「 马原(下) 」，归一化后的 courseKey 必须与后端 courseKeyOf 一致
        assertEquals("马原(下)", courseKeyOf("马原（下）"))
        assertEquals("马原(下)", courseKeyOf(" 马原(下) "))
        assertEquals("c语言程序设计", courseKeyOf("Ｃ语言\u3000程序 设计"))
    }
}
