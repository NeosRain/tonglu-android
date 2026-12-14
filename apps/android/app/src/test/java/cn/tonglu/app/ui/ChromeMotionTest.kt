package cn.tonglu.app.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import cn.tonglu.app.ui.nav.MainTab
import cn.tonglu.app.ui.startup.startupExitMillis
import cn.tonglu.app.ui.startup.startupMarkScale
import cn.tonglu.app.ui.startup.startupSettled
import org.junit.Assert.assertEquals
import org.junit.Test

class ChromeMotionTest {
    private val tile = Rect(20f, 100f, 80f, 160f)
    private val screen = Rect(0f, 0f, 400f, 800f)

    @Test fun 没有来源快照时展开首帧直接绘制目标() {
        // 场景：从未捕获快照的工具打开页面，首帧不能只剩空白底色（issue #049）
        val start = containerEnter(tile, screen, 12f, 0f, 0f, 0f, false)
        assertEquals(1f, start.contentAlpha, 0f)
    }

    @Test fun 没有快照时缩回仍能看到内容() {
        // 场景：工具页缩回到图标前，没有快照可接替时保留内容（issue #049）
        val open = containerEnter(tile, screen, 12f, 0f, 1f, 1f, false)
        val late = containerExit(open, tile, 12f, .85f, .85f, false)
        assertEquals(1f, late.contentAlpha, 0f)
    }

    @Test fun 胶囊上沿前完成渐隐() {
        // 场景：导航区域含系统手势条，底栏遮罩在胶囊上方渐隐，整条胶囊旁都不透字（issue #049）
        assertEquals(132.dp, navigationScrimHeight(108.dp))
        assertEquals(108.dp, navigationScrimHeight(84.dp))
    }

    @Test fun 无壁纸时首页和社区状态栏都延续顶栏颜色() {
        // 场景：无壁纸来回切换四个主页面，状态栏不出现灰色断层（issue #049）
        for (tab in MainTab.entries) {
            assertEquals(Color.White, mainStatusFill(tab, false, Color.White))
        }
        assertEquals(Color.Transparent, mainStatusFill(MainTab.Home, true, Color.White))
    }

    @Test fun 瓶盖落定后短暂退场而跳过时立即进入() {
        // 场景：冷启动动画播完，首页已就绪时淡出，禁止动效或点跳过时直接进入（issue #049）
        assertEquals(180, startupExitMillis(completed = true, skipped = false))
        assertEquals(0, startupExitMillis(completed = false, skipped = false))
        assertEquals(0, startupExitMillis(completed = true, skipped = true))
    }
    @Test fun 系统字标交接从原尺寸平滑收至落点() {
        // 场景：系统开屏交给应用时字标从原尺寸缩至标准大小，设置预览从较小尺寸放大（issue #049）
        assertEquals(1.35f, startupMarkScale(true, 0f), .001f)
        assertEquals(1.175f, startupMarkScale(true, .5f), .001f)
        assertEquals(1f, startupMarkScale(true, 1f), 0f)
        assertEquals(.9f, startupMarkScale(false, 0f), .001f)
    }

    @Test fun 首页接管后才允许通知弹窗() {
        // 场景：首次启动未授予通知权限，开屏播放与退出期间不弹系统对话框（issue #049）
        assertEquals(false, startupSettled(visible = true, idle = true))
        assertEquals(false, startupSettled(visible = false, idle = false))
        assertEquals(true, startupSettled(visible = false, idle = true))
    }
}
