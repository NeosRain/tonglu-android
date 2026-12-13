package cn.tonglu.app.ui

import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetableBackgroundScopeTest {
    @Test fun `照片背景只作用于课表卡片`() {
        // 场景：选中照片，分别渲染卡片和展开页，仅卡片使用照片。
        val photo = TimetableAppearance(background = TimetableBackground.Photo)
        assertEquals(TimetableBackground.Photo, photo.forSurface(homeCard = true).background)
        assertEquals(TimetableBackground.Theme, photo.forSurface(homeCard = false).background)
    }

    @Test fun `页面底色始终是主题底色`() {
        // 场景：设置纯色和压暗，展开课表，恢复主题背景且不叠遮罩。
        val solid = TimetableAppearance(background = TimetableBackground.Solid, dim = 60)
        assertEquals(TimetableBackground.Solid, solid.forSurface(homeCard = true).background)
        val page = solid.forSurface(homeCard = false)
        assertEquals(TimetableBackground.Theme, page.background)
        assertEquals(0, page.dimPercent(true))
    }

    @Test fun `暗夜模式照片压暗35%`() {
        // 场景：未手调压暗，暗夜模式显示课表照片，默认遮罩为 35%。
        assertEquals(35, TimetableAppearance(background = TimetableBackground.Photo).dimPercent(true))
    }
}
