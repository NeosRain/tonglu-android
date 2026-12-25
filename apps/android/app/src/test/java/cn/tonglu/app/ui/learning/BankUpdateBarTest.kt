package cn.tonglu.app.ui.learning

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.tonglu.app.data.coursebank.*
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w400dp-h870dp", application = android.app.Application::class)
class BankUpdateBarTest {
    @get:Rule val compose = createComposeRule()

    private fun show(counts: List<Int>, download: suspend (String) -> Unit = {}) {
        val local = counts.indices.map {
            SavedBank(CourseBankInfo("$it", "城市地理学", "期末", null, 1, 1, emptyMap(), "old", 0, 0,
                null, false, false), CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "判断", judge = true))))
        }
        val remote = local.mapIndexed { i, bank -> bank.info.copy(version = 2, count = counts[i]) }
        compose.setContent {
            var banks by remember { mutableStateOf(local) }
            val scope = rememberCoroutineScope()
            val queue = remember {
                BankUpdateQueue(scope, { update ->
                    download(update.remote.id)
                    val saved = update.local.copy(info = update.remote)
                    banks = banks.map { if (it.info.id == saved.info.id) saved else it }
                    saved
                }, {})
            }
            BankUpdateBar(bankUpdates(banks, remote), queue)
        }
    }

    @Test fun 更新后再刷失败时显示原因并进入旧版() {
        // 场景：选择更新后再刷但下载失败，提示原因且仍能使用原来的题库（issue #170）
        val info = CourseBankInfo("a", "城市地理学", "期末", null, 1, 1, emptyMap(), "old", 0, 0, null, false, false)
        val old = SavedBank(info, CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "判断", judge = true))))
        var reason = ""
        var version = 0
        compose.setContent {
            val scope = rememberCoroutineScope()
            val queue = remember { BankUpdateQueue(scope, { error("题库校验失败") }, { reason = it }) }
            val store = remember { CourseBankStore(androidx.test.core.app.ApplicationProvider.getApplicationContext(), "retry") }
            val start = rememberBankStart(store, mapOf("a" to BankUpdate(old, info.copy(version = 2)))) {
                queue.run(listOf(it.update), it.start)
            }
            LaunchedEffect(Unit) { start(old) { version = it.info.version } }
        }
        compose.onNodeWithText("更新后再刷").performClick()
        compose.runOnIdle {
            assertEquals("题库校验失败", reason)
            assertEquals(1, version)
        }
    }

    @Test fun 更新途中离开页面不进入练习也不报错() {
        // 场景：点「更新后再刷」后下载还没完就退出，不弹失败，也不突然打开练习（issue #170）
        val info = CourseBankInfo("a", "城市地理学", "期末", null, 1, 1, emptyMap(), "old", 0, 0, null, false, false)
        val old = SavedBank(info, CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "判断", judge = true))))
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        var reason = ""
        var started = false
        val queue = BankUpdateQueue(scope, { kotlinx.coroutines.awaitCancellation() }, { reason = it })
        queue.run(listOf(BankUpdate(old, info.copy(version = 2)))) { started = true }
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
        assertEquals("", reason)
        assertEquals(false, started)
        assertEquals(false, queue.busy)
    }

    @Test fun 题数没变时写内容有修订() {
        // 场景：新版题数没变，提示内容有修订并保留记录（issue #170）
        show(listOf(1))
        compose.onNodeWithText("内容有修订，作答记录会保留").assertIsDisplayed()
    }

    @Test fun 全部更新成功后提示条消失() {
        // 场景：三份逐个更新，过程中禁用按钮，全部成功后提示条消失（issue #170）
        val ready = CompletableDeferred<Unit>()
        show(listOf(24, 29, 32)) { ready.await() }
        compose.onNodeWithText("新增 82 题，作答记录会保留").assertIsDisplayed()
        compose.onNodeWithText("全部更新").performClick()
        compose.onNodeWithText("更新中 1/3").assertIsNotEnabled()
        ready.complete(Unit)
        compose.onNodeWithText("份题库有更新", substring = true).assertDoesNotExist()
        compose.onNodeWithText("全部更新").assertDoesNotExist()
    }

    @Test fun 失败的留下重试() {
        // 场景：中间一份失败不影响后续，重试该份成功后提示条消失（issue #170）
        var offline = true
        show(listOf(24, 29, 32)) { if (it == "1" && offline) error("网络异常") }
        compose.onNodeWithText("全部更新").performClick()
        compose.onNodeWithText("1 份没更新成功").assertIsDisplayed()
        compose.onNodeWithText("新增 28 题，作答记录会保留").assertIsDisplayed()
        offline = false
        compose.onNodeWithText("重试").performClick()
        compose.onNodeWithText("重试").assertDoesNotExist()
        compose.onNodeWithText("全部更新").assertDoesNotExist()
    }
}
