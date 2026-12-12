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

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class IslandPublisherTest {
    private val spec = IslandSpec("高数 3-201", title = "高数", text = "即将上课", progress = 40,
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
        // 场景：Android 16 构造标准进度通知并让系统运行倒计时。
        val notification = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.Course, spec)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(notification.extras.getBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertNull(notification.extras.getCharSequence(NotificationCompat.EXTRA_SHORT_CRITICAL_TEXT))
        assertTrue(notification.extras.containsKey(NotificationCompat.EXTRA_PROGRESS_SEGMENTS))
        assertEquals(1796954400000L, notification.`when`)
        assertEquals("高数 3-201", notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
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
