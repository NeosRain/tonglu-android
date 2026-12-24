package cn.tonglu.app.notify

import cn.tonglu.app.data.update.UpdateTransfer
import cn.tonglu.app.data.update.UpdateUiState
import org.junit.Assert.*
import org.junit.Test

class UpdateIslandThrottleTest {
    private val previous = UpdateUiState(downloading = true, transfer = UpdateTransfer.Full, progress = 69)

    @Test fun 百分比变化至少间隔一秒() {
        // 场景：69% 到 70%，半秒不发，满一秒可发（update-island）
        assertFalse(shouldPublishUpdate(previous, previous.copy(progress = 70), 500))
        assertTrue(shouldPublishUpdate(previous, previous.copy(progress = 70), 1000))
    }

    @Test fun 百分比相同不发() {
        // 场景：字节增加但百分比未变，超过一秒也不发（update-island）
        assertFalse(shouldPublishUpdate(previous, previous.copy(downloadedBytes = 123), 2000))
    }

    @Test fun 校验阶段立即发() {
        // 场景：进入校验，未满一秒立即发（update-island）
        assertTrue(shouldPublishUpdate(previous, previous.copy(progress = 100), 10))
    }
}
