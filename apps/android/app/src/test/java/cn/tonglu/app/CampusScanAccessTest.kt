package cn.tonglu.app

import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.data.listening.QuestionAttempt
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.ui.school.SchoolNavigation
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.RuntimeEnvironment

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], application = android.app.Application::class)
class CampusScanAccessTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val school = SchoolInfo("a", "辽东学院", "丹东")

    @Test fun 扫码学校与当前学校不一致不能读取() {
        // 场景：扫码后换校，即使同名也不放行（issue #116）
        val prefs = app.getSharedPreferences("scan", 0)
        SchoolNavigation(prefs, "local").also { it.visit(school); it.recordScan("a") }
        val scan = SchoolNavigation(prefs, "local").scan!!
        assertEquals("a", scan.schoolId)
        assertTrue(scan.time > 0)
        assertNull(SchoolNavigation(prefs, "other").scan)
        assertNull(guestAccess(school.copy(id = "b"), scan).schoolId)
        assertEquals(GuestAccess(false, null), guestAccess(school.copy(name = "其他大学"), scan))
    }

    @Test fun 未扫码时提供扫码和登录() {
        // 场景：仅支持扫码的学校显示额外的扫码按钮（issue #116）
        assertEquals(GuestAccess(true, null), guestAccess(school, null))
        assertEquals(GuestAccess(false, null), guestAccess(null, null))
    }

    @Test fun 扫码后可按该校下载并刷题() = runBlocking {
        // 场景：已扫码且仍在原校，允许打开课程题库（issue #116）
        val access = guestAccess(school, CampusScan("a", 123L))
        val body = """{"format":2,"materials":[],"questions":[{"id":"q","type":"judge","prompt":"1+1=2","judge":true}]}"""
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertNull(request.header("Authorization"))
            assertEquals("a", request.url.queryParameter("schoolId"))
            okhttp3.Response.Builder().request(request).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
        val api = retrofit2.Retrofit.Builder().baseUrl("https://example.invalid/").client(client).build()
            .create(CourseBankApi::class.java)
        val guest = CourseBankStore(app, SessionStore.LOCAL_OWNER, api)
        val info = CourseBankInfo("math", "数学", "判断", null, 1, 1, mapOf("judge" to 1),
            "38227a76137f7be528b043b6cc400b77fdc974b2b4f3ddf56cb9b8c3641f2b27", 0, 0, null, false, false)
        guest.download(info, access.schoolId)
        val question = guest.downloads("数学").single().bank.questions.single()
        assertTrue(CourseGrading.grade(question, CourseResponse.Judge(true))!!.correct)
    }

    @Test fun 登录时保留账号题库和同一作答并补入独有记录() = runBlocking {
        // 场景：已下载相同题库，账号文件优先，访客独有作答仍保留（issue #116）
        val guest = CourseBankStore(app, SessionStore.LOCAL_OWNER)
        val account = CourseBankStore(app, "account")
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "判断", judge = true)))
        fun saved(id: String, title: String) = SavedBank(CourseBankInfo(id, "数学", title, null, 1, 1,
            mapOf("judge" to 1), "hash", 0, 0, null, false, false), bank)
        guest.saveDownload(saved("a", "旧"))
        guest.saveDownload(saved("b", "新增"))
        account.saveDownload(saved("a", "已有"))
        guest.saveFavorites("a", setOf("q"))
        account.saveFavorites("a", setOf("q2"))
        val existing = QuestionAttempt(id = "1", correct = true, materialId = "a", questionKey = "a:q", mode = "course")
        account.practice.recordExam(listOf(existing))
        guest.practice.recordExam(listOf(existing.copy(correct = false), existing.copy(id = "2")))
        account.claimGuest()
        assertEquals(setOf("已有", "新增"), account.downloads().map { it.info.title }.toSet())
        assertEquals(setOf("q", "q2"), account.favorites("a"))
        assertEquals(setOf("1", "2"), account.practice.existingIds())
        assertTrue(account.practice.attempts().first { it.id == "1" }.correct)
        assertTrue(guest.downloadedIds().isEmpty())
        assertTrue(guest.practice.attempts().isEmpty())
    }

    @Test fun 换学校后移除旧学校题库并保留自己的内容() = runBlocking {
        // 场景：在甲校下载过题库、导入过自己的课、发布过题库，换到乙校，只移除从甲校下载的；收藏和作答保留
        val store = CourseBankStore(app, "switcher")
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q", "judge", "判断", judge = true)))
        fun save(id: String, mine: Boolean) = store.saveDownload(SavedBank(CourseBankInfo(id, "数学", id, null, 1, 1,
            mapOf("judge" to 1), "hash", 0, 0, null, mine, false), bank))
        store.keepSchool("甲")
        save("downloaded", mine = false)
        save("published", mine = true)
        store.saveLocal("自己导入", bank)
        store.saveFavorites("downloaded", setOf("q"))
        store.practice.recordExam(listOf(QuestionAttempt(id = "s1", correct = false, materialId = "downloaded",
            questionKey = "downloaded:q", mode = "course")))

        store.keepSchool("甲")
        assertTrue("downloaded" in store.downloadedIds())

        store.keepSchool("乙")
        assertEquals(setOf("published", "自己导入"), store.downloads().map { it.info.title }.toSet())
        assertEquals(setOf("q"), store.favorites("downloaded"))
        assertEquals(setOf("s1"), store.practice.existingIds())
    }
}
