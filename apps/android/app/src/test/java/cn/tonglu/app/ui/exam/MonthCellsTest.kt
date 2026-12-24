package cn.tonglu.app.ui.exam

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w1200dp-h800dp", application = android.app.Application::class)
class MonthCellsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `月末不满一周时补齐七格`() {
        // 场景：2026 年 12 月和 2027 年 1 月的月历末尾不足一周，都补满七格保持列对齐（issue #155）
        val december = monthCells(2026, 12)
        assertEquals(35, december.size)
        assertEquals(listOf(null, null, "2026-12-01"), december.take(3))
        assertEquals(listOf("2026-12-31", null, null), december.takeLast(3))

        val january = monthCells(2027, 1)
        assertEquals(42, january.size)
        assertEquals(listOf(null, null, null, null, null, "2027-01-01", "2027-01-02"), january.take(7))
        assertEquals(listOf("2027-01-31", null, null, null, null, null, null), january.takeLast(7))
    }

    @Test fun `整周结束的月份不多补一行`() {
        // 场景：2026 年 2 月从周日开始且正好二十八天，只生成四周二十八格（issue #155）
        val february = monthCells(2026, 2)
        assertEquals(28, february.size)
        assertEquals("2026-02-01", february.first())
        assertEquals("2026-02-28", february.last())
        assertTrue(february.none { it == null })
    }

    @Test fun `宽屏下日期格不超过四十八`() {
        // 场景：宽 1200dp 的平板上打开月历，每个日期格高度不超过 48dp（issue #156）
        compose.setContent {
            Box(Modifier.width(1200.dp)) {
                MonthGrid(year = 2026, month = 12, marked = emptySet(), selected = null, onSelect = {})
            }
        }
        val cells = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue(cells.size >= 31)
        val maxHeight = 48f * compose.density.density + 1f
        cells.forEach { node ->
            assertTrue(
                "日期格高度 ${node.boundsInRoot.height / compose.density.density}dp 超过 48dp",
                node.boundsInRoot.height <= maxHeight,
            )
        }
    }
}
