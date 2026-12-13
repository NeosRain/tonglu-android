package cn.tonglu.app.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePaletteTest {
    @Test fun `瓷蓝浅色主色是1B64F2`() {
        // 场景：选择晴空瓷蓝，切到浅色，使用钴蓝。
        assertEquals(Color(0xFF1B64F2), restoreAppPalette("Porcelain").colors(false).accent)
    }

    @Test fun `丹柿浅色主色是C4451C`() {
        // 场景：选择暖纸丹柿，切到浅色，使用丹柿橙。
        assertEquals(Color(0xFFC4451C), restoreAppPalette("Persimmon").colors(false).accent)
    }

    @Test fun `任一主题的暗夜模式都用曜石色值`() {
        // 场景：切换两个预设，进入暗夜模式，使用同一套曜石色板。
        assertEquals(listOf("晴空瓷蓝", "暖纸丹柿"), AppPalette.entries.map { it.label })
        val dark = AppPalette.entries.map { it.colors(true) }
        assertEquals(Color(0xFF090B10), dark.first().canvas)
        assertEquals(Color(0xFF6941FF), dark.first().accent)
        assertEquals(1, dark.distinct().size)
    }

    @Test fun `旧的苔林绿设置恢复成瓷蓝`() {
        // 场景：读取已删除的预设或空值，恢复设置，默认晴空瓷蓝。
        for (stored in listOf("Moss", "Ember", "Mist", null, "")) {
            assertEquals("Porcelain", restoreAppPalette(stored).name)
        }
    }
}
