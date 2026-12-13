package cn.tonglu.app.ui.classroom

import cn.tonglu.app.data.ClassroomRoom
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassroomLayoutTest {
    private fun room(number: String, warn: String? = null) =
        ClassroomRoom(number, number, 2, null, null, null, null, "FREE", null, warn)

    @Test fun 同层按门牌号升序() {
        // 场景：同层门牌乱序且位数不同，展示时按数字升序排列（12-12 条目 5）
        val layout = classroomBuildingLayout(listOf(room("214"), room("206"), room("218"), room("21")))
        assertEquals(listOf("21", "206", "214", "218"), layout.floors[2]?.map { it.room })
    }

    @Test fun 关门教室排在本层最后() {
        // 场景：小号教室夜间关门，排在开放教室之后且关门组内仍升序（12-12 条目 5）
        val layout = classroomBuildingLayout(listOf(room("203", "LOCKED_NIGHT"), room("201", "LOCKED_NIGHT"), room("210")))
        assertEquals(listOf("210", "201", "203"), layout.floors[2]?.map { it.room })
    }
}
