package cn.tonglu.app.notify

import cn.tonglu.app.data.update.*
import org.junit.Assert.*
import org.junit.Test

class UpdateIslandContentTest {
    private val release = UpdateRelease(999999, "1.5.0-beta.4", "", "", 81_000_000, 26, "")
    private val state = UpdateUiState(release = release, downloading = true, transfer = UpdateTransfer.Full,
        transferBytes = 81_000_000, downloadedBytes = 56_000_000, progress = 69)

    @Test fun 下载中显示百分比和大小() {
        // 场景：完整包下到 69%，显示版本、大小和取消按钮（update-island）
        val spec = requireNotNull(IslandContent.appUpdate(state))
        assertEquals("正在下载新版本", spec.title)
        assertEquals("1.5.0-beta.4 · 56 / 81 MB", spec.text)
        assertEquals("69%", spec.chipRight)
        assertEquals(69, spec.progress)
        assertEquals(listOf(IslandAction.CancelDownload), spec.actions)
    }

    @Test fun 小体积增量保留一位小数() {
        // 场景：增量包不足 10 MB，已下载和总量都保留一位小数（update-island）
        val delta = state.copy(transfer = UpdateTransfer.Delta, transferBytes = 6_200_000, downloadedBytes = 3_100_000, progress = 50)
        assertEquals("1.5.0-beta.4 · 3.1 / 6.2 MB", IslandContent.appUpdate(delta)?.text)
    }

    @Test fun 准备阶段不显示进度() {
        // 场景：正在核对基包，尚无百分比（update-island）
        val spec = requireNotNull(IslandContent.appUpdate(state.copy(transfer = UpdateTransfer.CheckingBase)))
        assertEquals("正在准备更新", spec.title)
        assertNull(spec.progress)
        assertNull(spec.chipRight)
    }

    @Test fun 校验阶段不能取消() {
        // 场景：已下满但尚未校验，不再给取消按钮（update-island）
        val spec = requireNotNull(IslandContent.appUpdate(state.copy(progress = 100)))
        assertEquals("正在校验安装包", spec.title)
        assertTrue(spec.actions.isEmpty())
    }

    @Test fun 下好后显示安装() {
        // 场景：校验通过，结果可划掉且可以安装（update-island）
        val spec = requireNotNull(IslandContent.appUpdate(state.copy(downloading = false, ready = true)))
        assertEquals("新版本下好了", spec.title)
        assertEquals("可安装", spec.chipRight)
        assertEquals(listOf(IslandAction.InstallUpdate), spec.actions)
        assertTrue(spec.dismissible)
    }

    @Test fun 失败后提示可继续() {
        // 场景：下载中断，保留可划掉的续传提示（update-island）
        val spec = requireNotNull(IslandContent.appUpdate(state.copy(downloading = false, error = "中断")))
        assertEquals("更新没下完", spec.title)
        assertEquals("已保留进度，点按继续", spec.text)
        assertTrue(spec.dismissible)
    }

    @Test fun 取消后不留通知() {
        // 场景：取消或没有更新时不显示通知（update-island）
        assertNull(IslandContent.appUpdate(state.copy(downloading = false)))
        assertNull(IslandContent.appUpdate(UpdateUiState()))
    }
}
