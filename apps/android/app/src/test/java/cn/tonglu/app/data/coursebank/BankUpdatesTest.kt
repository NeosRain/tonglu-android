package cn.tonglu.app.data.coursebank

import android.util.AtomicFile
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import cn.tonglu.app.data.listening.QuestionAttempt
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Windows 的 File.renameTo 不能覆盖目标。仅替换平台重命名操作，保留 AtomicFile 的读写和恢复流程。
@Implements(AtomicFile::class)
class BankAtomicFileShadow {
    companion object {
        @JvmStatic @Implementation
        fun rename(source: File, target: File) {
            Files.move(source.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [BankAtomicFileShadow::class], application = android.app.Application::class)
class BankUpdatesTest {
    private fun store() = CourseBankStore(ApplicationProvider.getApplicationContext(), "update")
    private fun bank(id: String, version: Int = 1, vararg ids: String): SavedBank {
        val questions = ids.map { CourseQuestion(it, "judge", "判断", judge = true) }
        return SavedBank(CourseBankInfo(id, "城市地理学", "期末", null, version, questions.size,
            emptyMap(), "sha$version", 0, 0, null, false, false), CourseBank(emptyList(), questions))
    }

    @Test fun 三份旧版都列出并算出新增题数() {
        // 场景：三份旧版对应三个已发布新版，按本机顺序列出新增题数（issue #170）
        val local = listOf("a", "b", "c").map { bank(it, 1, "q") }
        val updates = bankUpdates(local, listOf(local[2].info.copy(version = 2, count = 32),
            local[1].info.copy(version = 2, count = 29), local[0].info.copy(version = 2, count = 24, status = "PUBLISHED")))
        assertEquals(listOf(23, 28, 31), updates.map { it.added })
        assertEquals(82, updates.sumOf { it.added })
    }

    @Test fun 本机导入和审核中和同版本不算更新() {
        // 场景：本机导入、审核中、同版本、回退和不同 ID 的远端都不提示（issue #170）
        val local = listOf("local:a", "b", "c", "d").map { bank(it) }
        assertTrue(bankUpdates(local, listOf(bank("local:a", 2).info, bank("b", 2).info.copy(status = "REVIEWING"),
            bank("c").info, bank("d", 0).info, bank("e", 2).info)).isEmpty())
    }

    @Test fun 新版减少题目时新增题数为零() {
        // 场景：新版删除题目仍算修订，新增题数不显示负数（issue #170）
        val old = bank("a", 1, "q", "r")
        assertEquals(0, bankUpdates(listOf(old), listOf(bank("a", 2, "r").info)).single().added)
    }

    @Test fun 同一个新版本只问一次() {
        // 场景：选择先继续刷后重进不再询问，再出新版时重新询问（issue #170）
        val next = bank("a", 2).info
        assertTrue(store().markUpdatePrompt(next))
        assertFalse(store().markUpdatePrompt(next))
        assertTrue(store().markUpdatePrompt(next.copy(version = 3)))
        assertTrue(store().markUpdatePrompt(next.copy(id = "b")))
    }

    @Test fun 更新后学习记录都在() {
        // 场景：更新后作答、收藏、蒙题和上次题号保留，总题数换成新版（issue #170）
        val store = store()
        store.saveDownload(bank("a", 1, "q", "r"))
        store.practice.recordExam(listOf(QuestionAttempt(id = "x", questionId = "q", questionKey = "a:q",
            materialId = "a", chosen = 1, correct = true, answeredAt = 10L)))
        store.saveFavorites("a", setOf("q"))
        store.saveGuessed("a", setOf("x"))
        store.lastPractice = LastPractice("a", "城市地理学", 2, 2, 10L)
        store.saveDownload(bank("a", 2, "q", "r", "s"))
        assertEquals("x", store.practice.attempts().single().id)
        assertEquals(setOf("q"), store.favorites("a"))
        assertEquals(setOf("x"), store.guessed("a"))
        assertEquals("2/3", store.lastPractice?.position)
        val reopened = kotlinx.coroutines.runBlocking { this@BankUpdatesTest.store().downloads() }
        assertTrue(bankUpdates(reopened, listOf(bank("a", 2, "q", "r", "s").info)).isEmpty())
        assertEquals(2, reopened.single().info.version)
    }

    @Test fun 更新后没交的试卷还在() {
        // 场景：试卷的题都还在时迁移整张卷，再更新缺题时清理旧卷（issue #170）
        val store = store()
        val old = bank("a", 1, "q")
        val next = bank("a", 2, "q", "r")
        val removed = bank("a", 3, "r")
        val paper = MockExam(listOf("q"), 100L, mapOf("q" to "x"), mapOf("q" to ExamAnswer(setOf(1))))
        store.saveDownload(old)
        store.saveExam(old.info, paper)
        store.saveDownload(next)
        assertNull(store.mockExam(old.info))
        assertEquals(paper, store.mockExam(next.info))
        store.saveDownload(removed)
        assertNull(store.mockExam(next.info))
        assertNull(store.mockExam(removed.info))
    }
}
