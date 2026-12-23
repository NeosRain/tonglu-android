package cn.tonglu.app.data

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RegistrationInstallTest {
    @Test fun 同一安装重复申请验证码使用稳定随机标识() {
        // 场景：同一安装更换邮箱重试，仍能关联同一安装且不依赖硬件标识
        val context = RuntimeEnvironment.getApplication()
        val first = registrationInstallId(context)
        assertEquals(4, UUID.fromString(first).version())
        assertEquals(first, registrationInstallId(context))
    }
}
