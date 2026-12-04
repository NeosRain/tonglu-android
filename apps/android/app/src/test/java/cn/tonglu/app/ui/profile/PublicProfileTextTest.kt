package cn.tonglu.app.ui.profile

import cn.tonglu.app.data.ProfilePrivacyDto
import cn.tonglu.app.data.PublicProfileDto
import cn.tonglu.app.data.UpdatePublicProfileRequest
import com.google.gson.Gson
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException

class PublicProfileTextTest {
    private val privacy = ProfilePrivacyDto("PRIVATE", true, false, true, false)

    @Test
    fun `name patch omits every unrelated field`() {
        val input = profileNamePatch(" 林间 ")
        assertEquals("""{"displayName":"林间"}""", Gson().toJson(input))
    }

    @Test
    fun `bio patch normalizes line breaks`() {
        assertEquals(UpdatePublicProfileRequest(bio = "第一行\n第二行"), profileBioPatch(" 第一行\r\n第二行 "))
    }

    @Test
    fun `tags patch strips blank slots`() {
        assertEquals(UpdatePublicProfileRequest(profileTags = listOf("读书", "跑步")),
            profileTagsPatch(listOf(" 读书 ", "", " 跑步")))
    }

    @Test
    fun `privacy patch keeps false values and omits unchanged flags`() {
        val input = profilePrivacyPatch(privacy, privacy.copy(showFollows = false))
        assertEquals("""{"showFollows":false}""", Gson().toJson(input))
    }

    @Test
    fun `blank bio is serialized to clear the saved bio`() {
        val input = profileBioPatch(" \n ")
        assertEquals("", Gson().toJsonTree(input).asJsonObject.get("bio").asString)
    }

    @Test
    fun `bio limit counts emoji as one character and rejects overflow`() {
        val signature = "🌲".repeat(60)
        assertEquals(signature, profileBioPatch(signature).bio)
        val error = assertThrows(IllegalArgumentException::class.java) {
            profileBioPatch("${signature}林")
        }
        assertEquals("签名最多 60 字", error.message)
    }

    @Test
    fun `Unicode line separators count toward the server line limit`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            profileBioPatch("甲\r\n乙\u2028丙")
        }
        assertEquals("签名最多换行一次", error.message)
    }

    @Test
    fun `moderation message is surfaced as returned by the server`() {
        val error = httpError(400, """{"message":"资料未通过内容审核，请修改后再试"}""")
        assertEquals("资料未通过内容审核，请修改后再试", profileSaveErrorMessage(error))
    }

    @Test
    fun `server validation arrays describe the invalid field in Chinese`() {
        val error = httpError(400, """{"message":["bio must be shorter than or equal to 60 characters"]}""")
        assertEquals("签名最多 60 字", profileSaveErrorMessage(error))
    }

    @Test
    fun `signature quota rejection keeps the server retry guidance`() {
        val error = httpError(409, """{"message":"今天的签名已修改 10 次，请明天再试"}""")
        assertEquals("今天的签名已修改 10 次，请明天再试", profileSaveErrorMessage(error))
    }

    @Test
    fun `timeout is distinguishable from a rejected save`() {
        assertEquals("连接超时，请检查网络后重试", profileSaveErrorMessage(SocketTimeoutException()))
    }

    @Test
    fun `Gson treats missing badges as empty when consumed by the profile`() {
        val profile = Gson().fromJson("""{"id":"author"}""", PublicProfileDto::class.java)
        assertTrue(profile.badges.orEmpty().isEmpty())
    }

    private fun httpError(status: Int, body: String) = HttpException(Response.error<Unit>(status, body.toResponseBody()))
}
