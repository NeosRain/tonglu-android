package cn.tonglu.app.notify

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAskTest {
    @Test
    fun `首次启动没有课程时不询问`() {
        // 场景：首次启动还没有课程，不弹通知权限说明（issue #146）
        assertFalse(shouldAskNotificationPermission(
            granted = false, askedBefore = false, hasCourses = false, remindEnabled = true, userInitiated = false,
        ))
    }

    @Test
    fun `有课程后先说明再询问`() {
        // 场景：首次有了课程且尚未问过，先弹说明再请求通知权限（issue #146）
        assertTrue(shouldAskNotificationPermission(
            granted = false, askedBefore = false, hasCourses = true, remindEnabled = true, userInitiated = false,
        ))
    }

    @Test
    fun `选以后再说后不再自动询问`() {
        // 场景：用户选过「以后再说」，之后有课程也不再自动弹说明（issue #146）
        assertFalse(shouldAskNotificationPermission(
            granted = false, askedBefore = true, hasCourses = true, remindEnabled = true, userInitiated = false,
        ))
    }

    @Test
    fun `主动打开提醒时可以再问`() {
        // 场景：用户再次主动打开课前提醒，即使选过「以后再说」也可以再弹说明（issue #146）
        assertTrue(shouldAskNotificationPermission(
            granted = false, askedBefore = true, hasCourses = true, remindEnabled = true, userInitiated = true,
        ))
    }
}
