package cn.tonglu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultAvatarTest {
    @Test
    fun `没有昵称时显示人像图标`() {
        // 场景：用户没有昵称，头像显示现成的人像图标而不是旧品牌字（issue #145）
        assertEquals(AvatarFace.Person, avatarFace(null))
        assertEquals(AvatarFace.Person, avatarFace(""))
    }

    @Test
    fun `默认昵称也显示人像图标`() {
        // 场景：昵称是默认的「同学」，头像显示现成的人像图标而不是首字（issue #145）
        assertEquals(AvatarFace.Person, avatarFace("同学"))
    }

    @Test
    fun `有昵称时显示首字`() {
        // 场景：用户有自定义昵称，头像显示昵称首字（issue #145）
        assertEquals(AvatarFace.Initial("张"), avatarFace("张三"))
        assertEquals(AvatarFace.Initial("🌲"), avatarFace("🌲小林"))
    }
}
