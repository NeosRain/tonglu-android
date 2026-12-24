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

    @Test @Config(sdk = [36]) fun 更新下载的进度线头是黄点() {
        // 场景：Android 16 下载时请求上岛且线头为黄点（update-island）
        val n = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.AppUpdate, spec)
        assertTrue(n.extras.getBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertEquals(R.drawable.ic_update_dot, n.extras.getParcelable("android.progressTrackerIcon", android.graphics.drawable.Icon::class.java)!!.resId)
    }

    @Test @Config(sdk = [36]) fun 其他活动不带线头图标() {
        // 场景：课程进度线保持原样（update-island）
        val n = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.Course, spec)
        assertNull(n.extras.getParcelable("android.progressTrackerIcon", android.graphics.drawable.Icon::class.java))
    }

    @Test @Config(sdk = [36]) fun 更新结果可划掉且不请求上岛() {
        // 场景：更新结束后仅保留普通结果通知（update-island）
        val n = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.AppUpdate, spec.copy(dismissible = true))
        assertFalse(n.extras.getBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertEquals(0, n.flags and Notification.FLAG_ONGOING_EVENT)
    }

    @Test @Config(sdk = [36]) fun 关闭更新活动仍显示普通下载通知() {
        // 场景：关闭更新实时活动时，保留普通前台进度且两种协议都不请求上岛（update-island）
        val app = RuntimeEnvironment.getApplication()
        ShadowBuild.setManufacturer("Xiaomi")
        android.provider.Settings.System.putInt(app.contentResolver, "notification_focus_protocol", 3)
        val n = IslandAdapter.build(app, IslandScene.AppUpdate, spec, IslandAdapter.UPDATE_CHANNEL_ID)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(40, n.extras.getInt(Notification.EXTRA_PROGRESS))
        assertFalse(n.extras.getBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertFalse(n.extras.containsKey("miui.focus.param"))
        assertTrue(n.contentIntent.isActivity)
    }

    @Test @Config(sdk = [36]) fun 安装入口只接受本机通知一次() {
        // 场景：未登录点击安装，只有原通知能取回对应安装包指纹且不可重放（update-island）
        org.junit.Assume.assumeFalse(cn.tonglu.app.BuildConfig.STORE_BUILD)
        val app = RuntimeEnvironment.getApplication()
        val pending = UpdateDownloadService.open(app, "verified-package")
        assertTrue(pending.isActivity)
        val intent = org.robolectric.Shadows.shadowOf(pending).savedIntent
        val forged = android.content.Intent(intent).putExtra("installToken", "forged")
        assertNull(UpdateDownloadService.request(app, forged))
        assertEquals("verified-package", UpdateDownloadService.request(app, intent)?.installSha)
        assertNull(UpdateDownloadService.request(app, intent))
    }

    @Test @Config(sdk = [36]) fun 每种活动用自己的图标() {
        // 场景：六种活动各用自己的小图标，其余沿用品牌图标（island-v5）
        val context = RuntimeEnvironment.getApplication()
        val own = mapOf(IslandScene.Pomodoro to R.drawable.ic_island_pomodoro, IslandScene.Course to R.drawable.ic_island_course,
            IslandScene.CourseImport to R.drawable.ic_island_import, IslandScene.AppUpdate to R.drawable.ic_island_update,
            IslandScene.Courier to R.drawable.ic_island_courier, IslandScene.BookTrade to R.drawable.ic_island_book)
        for (scene in IslandScene.entries) {
            assertEquals(scene.label, own[scene] ?: R.drawable.ic_stat_pinggai,
                IslandAdapter.build(context, scene, spec).smallIcon.resId)
        }
    }

    @Test @Config(sdk = [36]) fun 进度按轮次分段() {
        // 场景：番茄钟四轮，进度条分成等长四段并用番茄色（island-v5）
        val context = RuntimeEnvironment.getApplication()
        val n = IslandAdapter.build(context, IslandScene.Pomodoro,
            spec.copy(progress = 138, progressMax = 400, segments = 4))
        val style = Notification.Builder.recoverBuilder(context, n).style as Notification.ProgressStyle
        assertEquals(listOf(100, 100, 100, 100), style.progressSegments.map { it.length })
        assertEquals(0xFFF2604C.toInt(), style.progressSegments.first().color)
        assertEquals(138, style.progress)
    }

    @Test @Config(sdk = [36]) fun 段数太多时画成一条() {
        // 场景：一次导入 30 门课，不切成碎点（island-v5）
        val context = RuntimeEnvironment.getApplication()
        val n = IslandAdapter.build(context, IslandScene.CourseImport,
            spec.copy(progress = 900, progressMax = 3000, segments = 30, expiresAt = null))
        val style = Notification.Builder.recoverBuilder(context, n).style as Notification.ProgressStyle
        assertEquals(listOf(3000), style.progressSegments.map { it.length })
    }

    @Test @Config(sdk = [36]) fun 没有进度的活动照样请求上岛() {
        // 场景：上课提醒没有进度条，仍上岛并在胶囊里显示教室（island-v5）
        val n = IslandAdapter.build(RuntimeEnvironment.getApplication(), IslandScene.Course, spec.copy(progress = null))
        assertTrue(n.extras.getBoolean(NotificationCompat.EXTRA_REQUEST_PROMOTED_ONGOING))
        assertEquals("3-201", n.extras.getCharSequence(NotificationCompat.EXTRA_SHORT_CRITICAL_TEXT))
    }
}
