package cn.tonglu.app.notify

import android.app.Notification
import androidx.core.app.NotificationCompat
import cn.tonglu.app.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class IslandPublisherTest {
    private val spec = IslandSpec("10:00 上课", chipRight = "3-201", title = "高等数学", text = "即将上课", progress = 40,
        deepLink = IslandLink("course"), endsAt = 1796954400000L)

    @Test @Config(sdk = [36]) fun `实时活动使用品牌小图标`() {
        // 场景：构造七个场景的实时活动，通知都使用瓶盖校区小图标。（island-polish）
        val context = RuntimeEnvironment.getApplication()
        for (scene in IslandScene.entries) {
            val notification = IslandAdapter.build(context, scene, spec)
            assertEquals(scene.label, R.drawable.ic_stat_pinggai, notification.smallIcon.resId)
        }
    }

    @Test @Config(sdk = [36]) fun `SDK36请求提升为实时活动`() {
        // 场景：Android 16 构造标准进度通知并分别传递完整标题和短教室（issue #048）
        val notification = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.Course, spec)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(notification.extras.getBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertEquals("3-201", notification.extras.getCharSequence(NotificationCompat.EXTRA_SHORT_CRITICAL_TEXT))
        assertTrue(notification.extras.containsKey(NotificationCompat.EXTRA_PROGRESS_SEGMENTS))
        assertEquals("高等数学", notification.extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    @Test @Config(sdk = [35, 36]) fun `上课提醒通知不显示倒计时钟`() {
        // 场景：展开课程通知，不显示倒计时、时间戳或重复课名（issue #048）
        val extras = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.Course, spec).extras
        assertFalse(extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertFalse(extras.getBoolean(Notification.EXTRA_SHOW_WHEN))
        assertNull(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
    }

    @Test @Config(sdk = [36]) fun `番茄钟仍显示倒计时`() {
        // 场景：番茄钟专注中，通知仍倒计时到结束时刻（issue #048）
        val timer = IslandSpec("专注 2/4", title = "番茄钟", text = "学习", progress = 40,
            deepLink = IslandLink("pomodoro"), endsAt = 1796954400000L)
        val notification = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.Pomodoro, timer)
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(1796954400000L, notification.`when`)
    }

    @Test @Config(sdk = [36]) fun `课程进度区分已过和剩余时间`() {
        // 场景：课前窗口已过四成，已过段为强调色，剩余段为三成不透明度（issue #048）
        val context = RuntimeEnvironment.getApplication()
        val notification = IslandAdapter.build(context, IslandScene.Course, spec)
        val style = Notification.Builder.recoverBuilder(context, notification).style as Notification.ProgressStyle
        assertEquals(listOf(40, 60), style.progressSegments.map { it.length })
        assertEquals(notification.color, style.progressSegments.first().color)
        assertEquals(77, android.graphics.Color.alpha(style.progressSegments.last().color))
    }

    @Test @Config(sdk = [36]) fun `小米课程摘要优先显示上课时间`() {
        // 场景：小米标准实时通知只有一个短文本，优先显示时间并保留展开标题（issue #048）
        ShadowBuild.setManufacturer("Xiaomi")
        val extras = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.Course, spec).extras
        assertEquals("10:00 上课", extras.getCharSequence(NotificationCompat.EXTRA_SHORT_CRITICAL_TEXT))
        assertEquals("高等数学", extras.getCharSequence(Notification.EXTRA_TITLE))
    }

    @Test @Config(sdk = [36]) fun `课程提醒刚开始只有剩余段`() {
        // 场景：课前窗口刚开始，进度为零，只绘制浅色剩余段（issue #048）
        val context = RuntimeEnvironment.getApplication()
        val notification = IslandAdapter.build(context, IslandScene.Course, spec.copy(progress = 0))
        val style = Notification.Builder.recoverBuilder(context, notification).style as Notification.ProgressStyle
        assertEquals(100, style.progressSegments.single().length)
        assertEquals(77, android.graphics.Color.alpha(style.progressSegments.single().color))
    }

    @Test @Config(sdk = [36]) fun `状态场景写入短状态`() {
        // 场景：二手书待面交，官方胶囊只显示短状态。
        val book = IslandSpec("线代 ¥18", chipRight = "待面交", title = "《线性代数》 · ¥18",
            text = "待面交", progress = 50, deepLink = IslandLink("book", "listing"))
        val notification = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.BookTrade, book)
        assertEquals("待面交",
            notification.extras.getCharSequence(NotificationCompat.EXTRA_SHORT_CRITICAL_TEXT).toString())
    }

    @Test @Config(sdk = [35]) fun `SDK35降级为普通常驻通知`() {
        // 场景：Android 15 保留内容、进度和常驻标志。
        val context = RuntimeEnvironment.getApplication()
        val notification = IslandAdapter.build(context, IslandScene.Course, spec.copy(actions = listOf(IslandAction.End))) {
            IslandAdapter.open(context, spec.deepLink)
        }
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertFalse(notification.extras.getBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertEquals("即将上课", notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(40, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals("结束", notification.actions.single().title.toString())
    }
}
