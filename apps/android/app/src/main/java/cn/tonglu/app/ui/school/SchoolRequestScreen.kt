package cn.tonglu.app.ui.school

import cn.tonglu.app.ui.glass.GlassTopBar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.community.communityErrorMessage
import cn.tonglu.app.data.community.communityResult
import cn.tonglu.app.data.school.SchoolFeature
import cn.tonglu.app.data.school.SchoolInfo
import cn.tonglu.app.data.school.SchoolRequestReceipt
import cn.tonglu.app.data.school.SubmitSchoolRequest
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.components.BackButton
import cn.tonglu.app.ui.filledSearchFieldColors
import kotlinx.coroutines.launch

internal data class SchoolFeaturePage(val school: SchoolInfo, val feature: SchoolFeature, val canRequest: Boolean)

@Composable
internal fun SchoolRequestScreen(
    page: SchoolFeaturePage,
    onClose: () -> Unit,
    onLogin: () -> Unit,
    onSubmit: (suspend (SubmitSchoolRequest) -> SchoolRequestReceipt)?,
) {
    val scope = rememberCoroutineScope()
    var jwUrl by remember(page) { mutableStateOf("") }
    var note by remember(page) { mutableStateOf("") }
    var busy by remember(page) { mutableStateOf(false) }
    var error by remember(page) { mutableStateOf<String?>(null) }
    var receipt by remember(page) { mutableStateOf<String?>(null) }
    val submit = onSubmit
    val message = receipt

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        GlassTopBar(Modifier.padding(horizontal = 8.dp)) {
            BackButton(onClick = onClose)
            Text(if (page.canRequest) "帮我们适配" else page.feature.title, style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(page.school.name, style = MaterialTheme.typography.titleMedium, color = AppColors.TextPrimary)
            if (!page.canRequest) {
                Text("这所学校的${page.feature.title}暂无可用数据", color = AppColors.TextSecondary)
            } else if (message != null) {
                Text(message, color = AppColors.TextPrimary)
            } else {
                Text("你们学校还没接入${page.feature.title}", color = AppColors.TextPrimary)
                Text("教务网址（选填）", color = AppColors.TextSecondary)
                TextField(jwUrl, { jwUrl = it.take(2048) }, modifier = Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    placeholder = { Text("学校公开教务网址") }, colors = filledSearchFieldColors())
                Text("备注（选填，最多 300 字）", color = AppColors.TextSecondary)
                TextField(note, { if (it.codePointCount(0, it.length) <= 300) note = it }, modifier = Modifier.fillMaxWidth(), enabled = !busy,
                    minLines = 3, maxLines = 5, colors = filledSearchFieldColors())
                Text("请勿填写学校身份的账号、密码或临时登录链接。", color = AppColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, color = AppColors.Danger) }
                if (submit == null) {
                    Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) { Text("登录后提交") }
                } else {
                    Button(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        busy = true
                        error = null
                        val request = SubmitSchoolRequest(page.feature.key, jwUrl.trim().takeIf(String::isNotEmpty), note.trim().takeIf(String::isNotEmpty))
                        scope.launch {
                            try {
                                communityResult { submit(request) }.onSuccess { receipt = it.message }
                                    .onFailure { error = communityErrorMessage(it, "提交失败，请重试") }
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text(if (busy) "提交中…" else "提交") }
                }
            }
        }
    }
}
