package cn.tonglu.app.notify

import android.app.Notification
import android.graphics.drawable.Icon
import android.provider.Settings
import cn.tonglu.app.R
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class HyperIslandParamsTest {
    private val course = IslandSpec("10:10 上课", "3-201", "高等数学", "10:10 上课 · 3-201 · 王老师",
        progress = 40, deepLink = IslandLink("course"), endsAt = 1800000000000L)

    private fun build(scene: IslandScene, spec: IslandSpec, manufacturer: String = "Xiaomi", protocol: Int = 3): Notification {
        val context = RuntimeEnvironment.getApplication()
        ShadowBuild.setManufacturer(manufacturer)
        Settings.System.putInt(context.contentResolver, "notification_focus_protocol", protocol)
        return IslandAdapter.build(context, scene, spec)
    }

    private fun params(notification: Notification): JSONObject {
        val raw = notification.extras.getString("miui.focus.param")
        assertNotNull(raw)
        return JSONObject(requireNotNull(raw)).getJSONObject("param_v2")
    }

    private fun JSONObject.big() = getJSONObject("param_island").getJSONObject("bigIslandArea")

    @Test fun `课前有到期时间和进度仍显示上课时间和短教室`() {
        // 场景：课前构建超级岛，左右分别展示上课时间和短教室且复用品牌图标（issue #057）
        val notification = build(IslandScene.Course, course)
        val root = params(notification)
        assertTrue(notification.extras.getString("miui.focus.param")!!.toByteArray().size <= 3072)
        val icon = notification.extras.getBundle("miui.focus.pics")!!.getParcelable("miui.focus.pic_app", Icon::class.java)
        assertEquals(R.drawable.ic_stat_pinggai, icon!!.resId)
        val big = root.big()
        val left = big.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo")
        assertEquals("10:10", left.getString("title"))
        assertEquals("上课", left.getString("content"))
        assertTrue(left.getBoolean("narrowFont"))
        assertEquals("3-201", big.getJSONObject("textInfo").getString("title"))
        assertEquals(2, big.length())
        assertEquals("10:10 上课 · 3-201 · 王老师", root.getJSONObject("baseInfo").getString("content"))
    }

    @Test fun `番茄钟优先显示分秒倒计时`() {
        // 场景：专注剩余不足一小时，右侧按结束时间倒计时（issue #057）
        val end = System.currentTimeMillis() + 600000L
        val spec = IslandSpec("专注 2/4", title = "番茄钟", text = "专注", progress = 40,
            deepLink = IslandLink("pomodoro"), endsAt = end)
        val big = params(build(IslandScene.Pomodoro, spec)).big()
        assertEquals("2/4", big.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo").getString("content"))
        val timer = big.getJSONObject("sameWidthDigitInfo").getJSONObject("timerInfo")
        assertEquals(-3, timer.getInt("timerType"))
        assertEquals(end, timer.getLong("timerWhen"))
    }

    @Test fun `录音按开始时间正计时`() {
        // 场景：录音进行中，右侧从原始开始时间正计时（issue #057）
        val spec = IslandContent.recording(1000L, 5000L)!!
        val timer = params(build(IslandScene.Recording, spec)).big().getJSONObject("sameWidthDigitInfo").getJSONObject("timerInfo")
        assertEquals(3, timer.getInt("timerType"))
        assertEquals(1000L, timer.getLong("timerWhen"))
    }

    @Test fun `录音暂停无右侧内容时只保留左侧`() {
        // 场景：暂停录音后没有时间或文字，右侧不写空组件（issue #057）
        val big = params(build(IslandScene.Recording, IslandContent.recording(1000L, 5000L, paused = true)!!)).big()
        assertEquals(setOf("imageTextInfoLeft"), big.keys().asSequence().toSet())
    }

    @Test fun `其他系统即使协议达标也不写焦点通知`() {
        // 场景：非小米设备协议值为三，保留标准通知（issue #057）
        assertFalse(build(IslandScene.Course, course, manufacturer = "Google").extras.containsKey("miui.focus.param"))
    }

    @Test fun `旧版协议不写焦点通知`() {
        // 场景：小米设备协议值为二，保留标准通知（issue #057）
        assertFalse(build(IslandScene.Course, course, protocol = 2).extras.containsKey("miui.focus.param"))
    }

    @Test fun `中文正文超过字节限制时整组回退`() {
        // 场景：正文字符数未达上限但编码超长，标准通知保留正文且不写图片和参数（issue #057）
        val extras = build(IslandScene.Course, course.copy(text = "课".repeat(1025))).extras
        assertFalse(extras.containsKey("miui.focus.param"))
        assertFalse(extras.containsKey("miui.focus.pics"))
        // 系统会把正文截到 1024 字，这里只核对标准通知仍保留正文。
        assertTrue(extras.getCharSequence(Notification.EXTRA_TEXT)!!.startsWith("课课课"))
    }

    @Test fun `截止时间恰好一小时使用时分秒`() {
        // 场景：报名截止还剩整一小时，倒计时保留小时位（issue #057）
        val spec = IslandContent.competition("1", "数学竞赛", 3601000L, true, 1000L)!!
        val root = hyperIslandParams(IslandScene.Competition, spec, 1000L, 0)!!.getJSONObject("param_v2")
        assertEquals("deadline", root.getString("business"))
        val timer = root.big().getJSONObject("sameWidthDigitInfo").getJSONObject("timerInfo")
        assertEquals(-1, timer.getInt("timerType"))
        assertEquals(1000L, timer.getLong("timerSystemCurrent"))
    }

    @Test fun `交易进度归一化并保留状态`() {
        // 场景：书名超过四字且交易有进度，左侧截短书名，右侧状态配百分比（issue #057）
        val spec = IslandSpec("大学英语教程 免费", "待面交", "大学英语教程", "待面交",
            progress = 1, progressMax = 4, deepLink = IslandLink("book"))
        val big = hyperIslandParams(IslandScene.BookTrade, spec, 0L, 0xFF123456.toInt())!!.getJSONObject("param_v2").big()
        assertEquals("大学英语", big.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo").getString("title"))
        val right = big.getJSONObject("progressTextInfo")
        assertEquals("待面交", right.getJSONObject("textInfo").getString("title"))
        assertEquals(25, right.getJSONObject("progressInfo").getInt("progress"))
        assertEquals("#4D123456", right.getJSONObject("progressInfo").getString("colorUnReach"))
    }
}
