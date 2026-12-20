package cn.tonglu.app.ui.home

import cn.tonglu.app.ui.home.HomeWidgetId.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeWidgetShopTest {
    private val hidden = HomeWidgetId.entries.map { it.key }.toSet()

    @Test fun `考试周先推荐考试倒计时`() {
        // 场景：考试在今天或七天后，打开商店，考试倒计时排在空教室前（issue #060）
        for (days in listOf(0, 7)) {
            assertEquals(listOf(Exams, Classroom), shopRecommendations(hidden, days, true).take(2))
        }
    }

    @Test fun `已添加的组件不再推荐`() {
        // 场景：考试倒计时已经添加，考试周打开商店，跳过它并优先推荐有数据的空教室（issue #060）
        assertEquals(listOf(Classroom, Context), shopRecommendations(setOf(Context.key, Classroom.key), 2, true))
    }

    @Test fun `没有空教室数据不推荐空教室`() {
        // 场景：本校没有空教室数据，打开商店，跳过空教室并按组件顺序补位（issue #060）
        val available = setOf(Context.key, Exams.key, Classroom.key, Tomorrow.key)
        assertEquals(listOf(Context, Exams, Tomorrow), shopRecommendations(available, null, false))
    }

    @Test fun `全部添加后没有推荐`() {
        // 场景：全部组件都已添加，即使命中考试和空教室情境，推荐也为空（issue #060）
        assertTrue(shopRecommendations(emptySet(), 1, true).isEmpty())
    }

    @Test fun `推荐最多三张`() {
        // 场景：所有组件都未添加且考试还剩八天，优先推荐空教室并按顺序补到三张（issue #060）
        assertEquals(listOf(Classroom, Context, Exams), shopRecommendations(hidden, 8, true))
    }

    @Test fun `每个组件颜色不同`() {
        // 场景：查看全部八种组件的预览，每种都有独立的双色渐变（issue #060）
        val gradients = HomeWidgetId.entries.map { it.shopColors }
        assertEquals(8, gradients.distinct().size)
        assertTrue(gradients.all { it.distinct().size == 2 })
    }
}
