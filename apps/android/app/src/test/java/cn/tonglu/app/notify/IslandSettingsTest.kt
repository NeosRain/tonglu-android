package cn.tonglu.app.notify

import cn.tonglu.app.data.books.BookRequestStatus
import org.junit.Assert.*
import org.junit.Test

class IslandSettingsTest {
    @Test fun `总开关关闭时所有场景返回空`() {
        // 场景：关闭总开关，所有实时活动内容都被隐藏。
        assertTrue(IslandScene.entries.all { IslandSettings(enabled = false).show(it, sample) == null })
    }

    @Test fun `单场景开关只关该场景`() {
        // 场景：仅关闭课程，其他场景仍可显示。
        val settings = IslandSettings(disabled = setOf(IslandScene.Course))
        assertNull(settings.show(IslandScene.Course, sample))
        assertEquals(sample, settings.show(IslandScene.Exam, sample))
    }

    private val sample = IslandSpec("课程", title = "课程", text = "即将开始", deepLink = IslandLink("course"))
}

class BookTradePollPlanTest {
    @Test fun `没有未结束请求不排程`() {
        // 场景：登录后所有请求都已结束，不安排轮询。
        assertNull(bookTradePollMinutes(true, listOf(BookRequestStatus.DONE, BookRequestStatus.DECLINED)))
    }

    @Test fun `未登录不排程`() {
        // 场景：退出登录后即使有旧待处理请求，也不安排轮询。
        assertNull(bookTradePollMinutes(false, listOf(BookRequestStatus.PENDING)))
    }

    @Test fun `有待处理请求排15分钟周期任务`() {
        // 场景：已登录且有待处理请求，安排十五分钟轮询。
        assertEquals(15L, bookTradePollMinutes(true, listOf(BookRequestStatus.PENDING)))
    }
}
