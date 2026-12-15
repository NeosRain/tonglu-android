package cn.tonglu.app.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import cn.tonglu.app.ui.books.*
import org.junit.Assert.*
import org.junit.Test

class MarketFlowTest {
    @Test fun 发布按钮靠内容区右下角排列() {
        // 场景：页面可发布时，按钮独立放在可用区域右下角，底栏不再插入第五项（issue #053）
        assertEquals(IntOffset(296, 592), publishAlignment.align(IntSize(64, 48), IntSize(360, 640), LayoutDirection.Ltr))
    }

    @Test fun 到达送达时间后禁止抢单但允许撤单和履约() {
        // 场景：订单刚好到期，跑腿人不能接，发单人能撤，已接单仍能标记送达（issue #053）
        assertNull(availableCourierAction("OPEN", false, 5000L, 5000L))
        assertEquals(CourierAction.Accept, availableCourierAction("OPEN", false, 5000L, 4999L))
        assertEquals(CourierAction.Cancel, availableCourierAction("OPEN", true, 5000L, 5001L))
        assertEquals(CourierAction.Deliver, availableCourierAction("ACCEPTED", false, 5000L, 5001L))
    }

    @Test fun 交易提交明确区分预约和付款() {
        // 场景：买家发送请求前核对金额和交接点，免费书和缺省地点有明确提示（issue #053）
        assertEquals("免费 · 双方协商交接地点", bookHandoffSummary(0, " "))
        assertEquals("¥12.50 · 南门", bookHandoffSummary(1250, " 南门 "))
    }
}
