package cn.tonglu.app.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class MainPageKeyTest {
    @Test fun `主页各页的 key 重启后不变`() {
        // 场景：应用被系统清掉后重新打开，每一页的 key 与上次相同，页内没保存的内容才恢复得回来（issue #148）
        val hashes = MainTab.entries.map { mainPageKey(it).hashCode() }
        assertEquals(listOf(2255103, 523718601, 64369290, 1355227529), hashes)
    }
}
