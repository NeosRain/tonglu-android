package cn.tonglu.app.data.community

import android.content.Context
import android.net.Uri
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.AppViewModel
import cn.tonglu.app.data.books.BeginBookPhoto
import cn.tonglu.app.data.books.BookPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/** 社区与二手书共用 /media 的申请、直传和确认。 */
internal suspend fun AppViewModel.uploadCommunityImage(context: Context, sessionId: String, uri: Uri): BookPhoto {
    val image = readEmojiFile(context, uri)
    val data = image.first
    val mime = image.second
    val ticket = communityAuthorized(sessionId) { beginBookPhoto(it, BeginBookPhoto(data.size, mime)) }
    requireHttpsUrl(ticket.uploadUrl)
    check(ticket.method == "PUT" && ticket.contentType == mime) { "图床上传参数异常，请重试" }
    withContext(Dispatchers.IO) {
        ApiFactory.storageClient.newBuilder().followRedirects(false).followSslRedirects(false).build()
            .newCall(Request.Builder().url(ticket.uploadUrl).put(data.toRequestBody(mime.toMediaType())).build())
            .execute().use { if (!it.isSuccessful) throw IOException("图片直传失败（HTTP ${it.code}）") }
    }
    return communityAuthorized(sessionId) { completeBookPhoto(it, ticket.id, emptyMap()) }
}
