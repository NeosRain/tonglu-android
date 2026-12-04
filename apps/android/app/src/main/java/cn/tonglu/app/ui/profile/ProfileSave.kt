package cn.tonglu.app.ui.profile

import cn.tonglu.app.data.ProfilePrivacyDto
import cn.tonglu.app.data.SessionExpiredException
import cn.tonglu.app.data.UpdatePublicProfileRequest
import cn.tonglu.app.data.toFriendlyMessage
import retrofit2.HttpException
import java.io.FileNotFoundException
import java.io.IOException
import java.net.SocketTimeoutException

private val profileLineBreak = Regex("\\r\\n|[\\r\\n\u0085\u2028\u2029]")

internal fun buildPublicProfileRequest(
    displayName: String, bio: String, tags: List<String>, privacy: ProfilePrivacyDto,
): UpdatePublicProfileRequest {
    val name = displayName.trim()
    val signature = profileLineBreak.replace(bio, "\n").trim()
    val labels = tags.map { it.trim() }.filter { it.isNotEmpty() }
    require(name.length in 2..24) { "昵称需要 2–24 字" }
    require(signature.codePointCount(0, signature.length) <= 60) { "签名最多 60 字" }
    require(signature.count { it == '\n' } <= 1) { "签名最多换行一次" }
    require(labels.size <= 3) { "最多填写 3 个标签" }
    require(labels.all { it.codePointCount(0, it.length) <= 8 }) { "每个标签最多 8 字" }
    require(labels.none { profileLineBreak.containsMatchIn(it) }) { "标签必须是单行文字" }
    require(labels.size == labels.toSet().size) { "标签不能重复" }
    // 空字符串要随 PATCH 发出，服务端据此清空签名。
    return UpdatePublicProfileRequest(
        name, signature, labels, privacy.profileVisibility,
        privacy.showLevel, privacy.showLikes, privacy.showFollows, privacy.showBoards,
    )
}

internal fun profileSaveErrorMessage(error: Throwable): String = when (error) {
    is SessionExpiredException -> "登录已过期，请重新登录"
    is SocketTimeoutException -> "连接超时，请检查网络后重试"
    is FileNotFoundException -> "无法读取选中的图片，请重新选择"
    is IOException -> error.message?.takeIf { it.any { char -> char in '\u4e00'..'\u9fff' } }
        ?: "网络连接失败，请检查网络后重试"
    is HttpException -> when (error.code()) {
        401 -> "登录已过期，请重新登录"
        404 -> "找不到当前资料，请重新打开后再试"
        429 -> "操作过于频繁，请稍后再试"
        else -> error.toFriendlyMessage().split("；").joinToString("；") { message ->
            when {
                message.startsWith("bio ") -> "签名最多 60 字"
                message.startsWith("displayName ") -> "昵称需要 2–24 字"
                message.startsWith("each value in profileTags ") -> "每个标签最多 8 字"
                message.startsWith("profileTags ") -> "最多填写 3 个标签，每个最多 8 字"
                message.any { it in '\u4e00'..'\u9fff' } && message != "请求失败（${error.code()}）" -> message
                error.code() >= 500 -> "服务器暂时无法完成保存，请稍后重试（${error.code()}）"
                error.code() == 403 -> "当前账号没有权限执行此操作"
                else -> "服务器未接受此次保存（${error.code()}）"
            }
        }
    }
    is IllegalArgumentException -> error.message?.takeIf { it.any { char -> char in '\u4e00'..'\u9fff' } }
        ?: "资料格式有误，请检查后重试"
    else -> "处理资料时出错，请重试"
}
