package cn.tonglu.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelThresholdsTest {
    @Test fun `客户端门槛与服务端新的八级表一致`() {
        // 场景：服务端降低升级门槛后，手机上显示的等级和还差多少经验要一致（issue #125）
        listOf(0 to 1, 20 to 2, 50 to 3, 130 to 4, 300 to 5, 600 to 6, 1200 to 7, 2200 to 8).forEach { (exp, level) ->
            assertEquals(level, Levels.levelFromExp(exp))
        }
        assertEquals(80, Levels.expToNext(50))
        assertEquals(0, Levels.expToNext(2200))
    }
}
