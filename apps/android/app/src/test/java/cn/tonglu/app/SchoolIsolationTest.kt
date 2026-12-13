package cn.tonglu.app

import cn.tonglu.app.data.TongluApi
import cn.tonglu.app.data.competition.RemoteSubscription
import cn.tonglu.app.data.competition.forSchool
import cn.tonglu.app.data.competition.toSubscription
import cn.tonglu.app.data.competition.fetchCompetitions
import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.data.school.activeSchool
import cn.tonglu.app.data.school.featureAvailability
import cn.tonglu.app.ui.tools.ToolCatalog
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class SchoolIsolationTest {
    private val other = SchoolInfo("other", "其他学校", "沈阳", features = emptyList())
    private val home = SchoolInfo("school:liaodong", "辽东学院", "丹东", features = listOf("site"))

    @Test fun 别校工具页不出现生活缴费和学习通() {
        // 场景：未接入学校打开全部工具及网站，不显示缴费或学习通，保留通用工具。
        val titles = (ToolCatalog.entriesFor(other) + ToolCatalog.websitesFor(other)).map { it.title }
        assertFalse("生活缴费" in titles || "学习通" in titles)
        assertTrue("文件互传" in titles)
    }

    @Test fun 别校首页校园卡片只显示即将支持() {
        // 场景：未接入学校查看首页，专属服务仅保留校园网站申请入口。
        assertEquals("校园网站", ToolCatalog.homeSiteRequest(other, emptyList())?.title)
        assertNull(ToolCatalog.homeSiteRequest(other, listOf(ToolCatalog.campusWebsites)))
        assertEquals("即将支持", other.featureAvailability(SchoolFeature.SITE).label)
    }

    @Test fun 辽东学院校园入口照常显示() {
        // 场景：辽东学院已开通网站，保留缴费和学习通。
        assertTrue(ToolCatalog.entriesFor(home).any { it.title == "生活缴费" })
        assertTrue(ToolCatalog.websitesFor(home).any { it.title == "学习通" })
    }

    @Test fun 逛辽东学院时显示辽东入口() {
        // 场景：别校用户逛辽东学院，按正在浏览的学校展示入口。
        assertTrue(ToolCatalog.websitesFor(activeSchool(other, home)).any { it.title == "图书馆" })
    }

    @Test fun 订阅只展示当前学校的赛事() {
        // 场景：账号订阅过多所学校，切校时不显示其他学校或缺少学校标识的旧条目。
        val subscriptions = listOf(
            RemoteSubscription(eventId = "a", deadlineId = "1", schoolId = "other"),
            RemoteSubscription(eventId = "b", deadlineId = "2", schoolId = "school:liaodong"),
            RemoteSubscription(eventId = "c", deadlineId = "3"),
        ).mapNotNull { it.toSubscription() }
        assertEquals(listOf("a"), subscriptions.forSchool("other").map { it.eventId })
        assertTrue(subscriptions.forSchool(null).isEmpty())
    }

    @Test fun 别校竞赛请求带本校schoolId() = runBlocking {
        // 场景：别校打开竞赛目录，检查 Retrofit 实际发出的查询参数。
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("other", request.url.queryParameter("schoolId"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("""{"schoolId":"other","items":[]}""".toResponseBody()).build()
        }.build()
        val api = Retrofit.Builder().baseUrl("https://test.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(TongluApi::class.java)
        assertEquals("other", api.fetchCompetitions(other.id).schoolId)
    }
}
