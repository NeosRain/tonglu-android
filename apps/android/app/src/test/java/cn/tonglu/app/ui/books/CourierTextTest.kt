package cn.tonglu.app.ui.books

import org.junit.Assert.assertEquals
import org.junit.Test

class CourierTextTest {
    @Test fun 跑腿费文案() {
        // 场景：整元跑腿费保留一位小数，精确到分时不舍入（12-12 条目 #20）
        assertEquals("¥3.0", courierFee(300))
        assertEquals("¥3.05", courierFee(305))
    }

    @Test fun 跑腿费输入精确到分() {
        // 场景：发单时按分精确换算，零元、超出两位小数或越界不能提交（12-12 条目 #20）
        assertEquals(305, courierCents("3.05"))
        assertEquals(null, courierCents("0"))
        assertEquals(null, courierCents("3.005"))
        assertEquals(null, courierCents("21474836.48"))
    }

    @Test fun 订单操作随角色和状态变化() {
        // 场景：大厅不能自接，接单人送达后仅发单人可确认，终态无操作（12-12 条目 #20）
        assertEquals("cancel", courierAction("OPEN", true)?.key)
        assertEquals("accept", courierAction("OPEN", false)?.key)
        assertEquals(null, courierAction("ACCEPTED", true))
        assertEquals("deliver", courierAction("ACCEPTED", false)?.key)
        assertEquals("complete", courierAction("DELIVERED", true)?.key)
        assertEquals(null, courierAction("DELIVERED", false))
        assertEquals(null, courierAction("COMPLETED", true))
        assertEquals(null, courierAction("CANCELLED", true))
    }
}
