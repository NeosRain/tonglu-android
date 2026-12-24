package cn.tonglu.app.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import cn.tonglu.app.data.CampusIdentityDto
import cn.tonglu.app.data.LocalSession

internal val LocalPublishGate = staticCompositionLocalOf<PublishGate?> { null }

/** 发布前要先做的事；null 表示可以直接发布。 */
internal enum class PublishBlock(val title: String, val text: String, val action: String) {
    Unverified("先完成校园认证", "认证后就能发帖、回复和快聊。没认证也可以浏览、点赞和刷题。", "去认证"),
    Pending("校园认证审核中", "审核通过后就能发帖、回复和快聊。", "查看进度"),
}

/**
 * 服务器要求认证时，没认证只能看、不能发（issue #137）。真正的限制在服务端，这里只是提前说明，
 * 免得写完一大段才被拒绝。认证状态还没查到时放行，由服务端判断。
 */
internal fun publishBlock(session: LocalSession?, identity: CampusIdentityDto?): PublishBlock? = when {
    session == null || identity == null || !identity.publishRequiresVerification || identity.studentVerified -> null
    session.role == "ADMIN" || session.staffRole != null -> null
    identity.applications.any { it.status == "PENDING" } -> PublishBlock.Pending
    else -> PublishBlock.Unverified
}

internal class PublishGate(private val block: () -> PublishBlock?) {
    var asking by mutableStateOf<PublishBlock?>(null)

    /** 可以发布时返回 true；否则弹出去认证的说明。 */
    fun pass(): Boolean {
        asking = block()
        return asking == null
    }
}

@Composable
internal fun PublishGateDialog(gate: PublishGate, onVerify: () -> Unit) {
    val block = gate.asking ?: return
    OriginAlertDialog(
        onDismissRequest = { gate.asking = null },
        title = { Text(block.title) },
        text = { Text(block.text) },
        confirmButton = { TextButton(onClick = { closeWith { gate.asking = null; onVerify() } }) { Text(block.action) } },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("先看看") } },
    )
}
