package cn.tonglu.app.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import cn.tonglu.app.ui.whiteContrastOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN", application = android.app.Application::class)
class ProfileCoverStyleTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun reset() {
        context.getSharedPreferences("tonglu_settings", Context.MODE_PRIVATE).edit().clear().commit()
        ThemeAccent.load(context)
        ProfileCoverStyle.load(context)
    }

    @Test fun 没有设置过时颜色和原来完全一样() {
        // 场景：从未改过「我的」页顶部颜色，有头像色和没有头像色时端点都与原实现一致（issue #102）
        val withAvatar = ProfileCoverStyle.resolve(
            avatarColor = Color(0xFF336699), accent = Color(0xFF058844), dark = false,
        )
        assertEquals(0xFF2D609B.toInt(), withAvatar.start.toArgb())
        assertEquals(0xFF68538A.toInt(), withAvatar.end.toArgb())

        val withoutAvatar = ProfileCoverStyle.resolve(
            avatarColor = null, accent = Color(0xFF058844), dark = false,
        )
        assertEquals(0xFF18717D.toInt(), withoutAvatar.start.toArgb())
        assertEquals(0xFF676073.toInt(), withoutAvatar.end.toArgb())
    }

    @Test fun 跟随主题色时换主题色封面一起变() {
        // 场景：选择跟随主题色，切换主题强调色后封面颜色跟着变且不再使用头像色（issue #102）
        ProfileCoverStyle.selectSource(context, ProfileCoverSource.FollowTheme)
        val avatar = Color(0xFF336699)
        val green = ProfileCoverStyle.resolve(avatar, Color(0xFF058844), dark = false)
        val blue = ProfileCoverStyle.resolve(avatar, Color(0xFF316DF7), dark = false)
        assertNotEquals(green.start.toArgb(), blue.start.toArgb())
        assertNotEquals(green.end.toArgb(), blue.end.toArgb())
        assertEquals(
            green,
            ProfileCoverStyle.resolve(null, Color(0xFF058844), dark = false),
        )
    }

    @Test fun 自定义颜色不影响全局主题色() {
        // 场景：改「我的」页顶部自定义颜色，全局主题色保持不变，之后改主题色顶部颜色也不跟着变（issue #102）
        ThemeAccent.select(context, Color(0xFF8844AA))
        val paletteBefore = ThemeAccent.palette
        val rawBefore = ThemeAccent.rawArgb
        val customBefore = ThemeAccent.isCustom

        ProfileCoverStyle.selectCustom(context, Color(0xFF4CAF50))
        assertEquals(paletteBefore, ThemeAccent.palette)
        assertEquals(rawBefore, ThemeAccent.rawArgb)
        assertEquals(customBefore, ThemeAccent.isCustom)

        val cover = ProfileCoverStyle.resolve(Color(0xFF336699), Color(0xFF058844), dark = false)
        assertEquals(
            ThemeAccent.safeAccent(Color(0xFF4CAF50), dark = false).toArgb(),
            cover.start.toArgb(),
        )

        ThemeAccent.select(context, Color(0xFF112233))
        assertEquals(
            cover,
            ProfileCoverStyle.resolve(Color(0xFF336699), Color(0xFF058844), dark = false),
        )
    }

    @Test fun 选很浅的颜色时白字仍然清楚() {
        // 场景：自定义黄、白、浅粉，浅色和深色下渐变两端及纯色的白字对比度都不低于 4.5（issue #102）
        for (color in listOf(Color.Yellow, Color.White, Color(0xFFFFC0CB))) {
            ProfileCoverStyle.selectCustom(context, color)
            for (dark in listOf(false, true)) {
                for (fill in listOf(ProfileCoverFill.Gradient, ProfileCoverFill.Solid)) {
                    ProfileCoverStyle.selectFill(context, fill)
                    val cover = ProfileCoverStyle.resolve(Color(0xFF336699), Color(0xFF058844), dark)
                    assertTrue(
                        "color=${color.toArgb()} dark=$dark fill=$fill start=${cover.start.toArgb()}",
                        whiteContrastOf(cover.start) >= 4.5f,
                    )
                    assertTrue(
                        "color=${color.toArgb()} dark=$dark fill=$fill end=${cover.end.toArgb()}",
                        whiteContrastOf(cover.end) >= 4.5f,
                    )
                }
            }
        }
    }

    @Test fun 纯色时两端颜色相同() {
        // 场景：自定义或跟随主题色切到纯色，渐变两端颜色相同；切回渐变两端不同（issue #102）
        ProfileCoverStyle.selectCustom(context, Color(0xFF4CAF50))
        ProfileCoverStyle.selectFill(context, ProfileCoverFill.Solid)
        val custom = ProfileCoverStyle.resolve(Color(0xFF336699), Color(0xFF058844), dark = false)
        assertEquals(custom.start, custom.end)

        ProfileCoverStyle.selectSource(context, ProfileCoverSource.FollowTheme)
        val follow = ProfileCoverStyle.resolve(Color(0xFF336699), Color(0xFF058844), dark = false)
        assertEquals(follow.start, follow.end)

        ProfileCoverStyle.selectFill(context, ProfileCoverFill.Gradient)
        val gradient = ProfileCoverStyle.resolve(Color(0xFF336699), Color(0xFF058844), dark = false)
        assertNotEquals(gradient.start.toArgb(), gradient.end.toArgb())
    }

    @Test fun 深色模式下渐变也看得出来() {
        // 场景：深色模式选红色渐变，末端亮度不到起点的一半，不会看成纯色（issue #102）
        ProfileCoverStyle.selectCustom(context, Color.Red)
        val cover = ProfileCoverStyle.resolve(null, Color(0xFF058844), dark = true)
        assertTrue(cover.end.luminance() < cover.start.luminance() * .5f)
    }

    @Test fun `重启后保留选择，存的值损坏时回到默认`() {
        // 场景：保存自定义颜色和纯色后重新加载仍保留；偏好值损坏时回到原来的默认渐变（issue #102）
        ProfileCoverStyle.selectCustom(context, Color(0xFF3366AA))
        ProfileCoverStyle.selectFill(context, ProfileCoverFill.Solid)
        ProfileCoverStyle.load(context)
        assertEquals(ProfileCoverSource.Custom, ProfileCoverStyle.source)
        assertEquals(ProfileCoverFill.Solid, ProfileCoverStyle.fill)
        assertEquals(Color(0xFF3366AA).toArgb(), ProfileCoverStyle.customArgb)

        val prefs = context.getSharedPreferences("tonglu_settings", Context.MODE_PRIVATE)
        prefs.edit()
            .putString(ProfileCoverStyle.SOURCE_KEY, "broken")
            .putString(ProfileCoverStyle.FILL_KEY, "broken")
            .putString(ProfileCoverStyle.CUSTOM_KEY, "not-an-int")
            .commit()
        ProfileCoverStyle.load(context)
        assertEquals(ProfileCoverSource.Default, ProfileCoverStyle.source)
        assertEquals(ProfileCoverFill.Gradient, ProfileCoverStyle.fill)
        assertNull(ProfileCoverStyle.customArgb)
        val fallback = ProfileCoverStyle.resolve(Color(0xFF336699), Color(0xFF058844), dark = false)
        assertEquals(0xFF2D609B.toInt(), fallback.start.toArgb())
        assertEquals(0xFF68538A.toInt(), fallback.end.toArgb())
    }
}
