package cn.tonglu.app.notify

import android.app.Notification
import android.graphics.Color
import android.graphics.drawable.Icon
import android.provider.Settings
import cn.tonglu.app.R
import cn.tonglu.app.data.coursebank.CourseImportRow
import cn.tonglu.app.data.coursebank.ImportBatch
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class HyperIslandParamsTest {
    private fun importing(protocol: Int = 3): Notification {
        val row = CourseImportRow("遥感", "AI 正在出题", progress = 40)
        val spec = requireNotNull(IslandContent.courseImport(ImportBatch(listOf(row), emptyList(), true)))
        return build(IslandScene.CourseImport, spec, protocol = protocol)
    }

    @Test fun 导入题库的小岛带进度环() {
        // 场景：转题收起到小岛，图标外从顶部画进度环（issue #112）
        val small = params(importing()).getJSONObject("param_island").getJSONObject("smallIslandArea")
        val combined = small.getJSONObject("combinePicInfo")
        assertEquals("miui.focus.pic_app", combined.getJSONObject("picInfo").getString("pic"))
        val ring = combined.getJSONObject("progressInfo")
        assertTrue(ring.getBoolean("isCCW"))
        assertEquals(40, ring.getInt("progress"))
        assertFalse(small.has("picInfo"))
    }

    @Test fun 导入题库的大岛只显示短名和百分比() {
        // 场景：转题展开大岛，左边导题，右边进度环和百分比（issue #112）
        val big = params(importing()).big()
        assertEquals(2, big.length())
        val left = big.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo")
        assertEquals("导题", left.getString("title"))
        assertEquals("", left.optString("content"))
        val right = big.getJSONObject("progressTextInfo")
        assertEquals(40, right.getJSONObject("progressInfo").getInt("progress"))
        assertEquals("40%", right.getJSONObject("textInfo").getString("title"))
    }

    @Test fun 导入题库展开卡不重复文字() {
        // 场景：展开卡只留标题、课名和导题紫色进度条，不叠系统样式（issue #112）
        val notification = importing()
        val root = params(notification)
        val base = root.getJSONObject("baseInfo")
        assertEquals("正在导入题库", base.getString("title"))
        assertEquals("遥感 · 40%", base.getString("content"))
        val bar = root.getJSONObject("progressInfo")
        assertEquals(40, bar.getInt("progress"))
        assertEquals("#FFBBA8FF", bar.getString("colorProgress"))
        assertEquals(bar.getString("colorProgress"), bar.getString("colorProgressEnd"))
        assertEquals(40, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertNull(notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
        assertFalse(Notification.Builder.recoverBuilder(RuntimeEnvironment.getApplication(), notification).style is Notification.ProgressStyle)
    }

    @Test fun 旧协议仍用系统实时进度() {
        // 场景：超级岛协议不支持时，导入沿用系统实时通知（issue #112）
        val notification = importing(protocol = 2)
        assertFalse(notification.extras.containsKey("miui.focus.param"))
        assertTrue(Notification.Builder.recoverBuilder(RuntimeEnvironment.getApplication(), notification).style is Notification.ProgressStyle)
    }

    @Test fun 其他场景的小岛保持只有图标() {
        // 场景：课前通知也有进度，小岛仍只有图标（issue #112）
        val small = params(build(IslandScene.Course, course)).getJSONObject("param_island").getJSONObject("smallIslandArea")
        assertEquals(1, small.length())
        assertEquals("miui.focus.pic_app", small.getJSONObject("picInfo").getString("pic"))
    }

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
        // 场景：课前构建超级岛，左右分别展示上课时间和短教室并用上课图标（issue #057）
        val notification = build(IslandScene.Course, course)
        val root = params(notification)
        assertTrue(notification.extras.getString("miui.focus.param")!!.toByteArray().size <= 3072)
        val icon = notification.extras.getBundle("miui.focus.pics")!!.getParcelable("miui.focus.pic_app", Icon::class.java)
        assertEquals(R.drawable.ic_island_course, icon!!.resId)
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
        val spec = IslandSpec("大学英语教程", "待面交", "大学英语教程", "待面交",
            progress = 1, progressMax = 4, deepLink = IslandLink("book"))
        val big = hyperIslandParams(IslandScene.BookTrade, spec, 0L, 0xFF123456.toInt())!!.getJSONObject("param_v2").big()
        assertEquals("大学英语", big.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo").getString("title"))
        val right = big.getJSONObject("progressTextInfo")
        assertEquals("待面交", right.getJSONObject("textInfo").getString("title"))
        assertEquals(25, right.getJSONObject("progressInfo").getInt("progress"))
        assertEquals("#4D123456", right.getJSONObject("progressInfo").getString("colorUnReach"))
    }

    private fun updating(percent: Int) = build(IslandScene.AppUpdate,
        IslandSpec("更新", "$percent%", "正在下载新版本", "56 / 81 MB", percent, deepLink = IslandLink("app-update")))

    @Test fun 更新下载的线头图在图片包里() {
        // 场景：HyperOS 展开卡的下载进度条用黄点当线头且参数不超限（update-island）
        val n = updating(69)
        val param = params(n)
        assertEquals("app-update", param.getString("business"))
        val key = param.getJSONObject("progressInfo").getString("picForward")
        assertEquals(R.drawable.ic_update_dot, n.extras.getBundle("miui.focus.pics")!!.getParcelable(key, Icon::class.java)!!.resId)
        assertTrue(n.extras.getString("miui.focus.param")!!.toByteArray().size <= 3072)
    }

    @Test fun 更新下载的大岛左边是进度环右边只有百分比() {
        // 场景：下载安装包时缩成岛，摄像头左边是小圆环，右边是百分比，不再放「更新」二字撑宽（issue #179）
        val n = updating(69)
        val big = params(n).big()
        assertEquals(2, big.length())
        val left = big.getJSONObject("imageTextInfoLeft")
        assertFalse(left.has("textInfo"))
        val key = left.getJSONObject("picInfo").getString("pic")
        assertEquals(Icon.TYPE_BITMAP, n.extras.getBundle("miui.focus.pics")!!.getParcelable(key, Icon::class.java)!!.type)
        assertEquals("69%", big.getJSONObject("textInfo").getString("title"))
    }

    @Test fun 更新下载的小岛带进度环() {
        // 场景：岛被挤成小圆点时，图标外仍有一圈下载进度（issue #179）
        val n = updating(69)
        val small = params(n).getJSONObject("param_island").getJSONObject("smallIslandArea").getJSONObject("combinePicInfo")
        assertEquals(69, small.getJSONObject("progressInfo").getInt("progress"))
        val key = small.getJSONObject("picInfo").getString("pic")
        assertEquals(R.drawable.ic_island_update, n.extras.getBundle("miui.focus.pics")!!.getParcelable(key, Icon::class.java)!!.resId)
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun 进度环从顶部顺时针填充() {
        // 场景：下载到四分之一，右上弧是亮色，左侧弧仍是淡色，四角透明（issue #179）
        val ring = islandRing(RuntimeEnvironment.getApplication(), R.drawable.ic_island_update, 25, 0xFF6FE0AE.toInt())
        assertEquals(255, Color.alpha(ring.getPixel(107, 25)))
        assertTrue(Color.alpha(ring.getPixel(8, 66)) in 1..120)
        assertEquals(0, Color.alpha(ring.getPixel(0, 0)))
    }
}
