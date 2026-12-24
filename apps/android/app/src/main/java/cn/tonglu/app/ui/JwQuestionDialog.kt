package cn.tonglu.app.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.jw.JwQuestion
import cn.tonglu.app.data.jw.JwScriptSession
import cn.tonglu.app.ui.components.AppTextField

/** 网页线程收到的消息统一转到主线程处理。 */
internal class JwNativeBridge(private val receive: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun postMessage(message: String) { main.post { receive(message) } }
}

internal fun jwScript(context: Context, asset: String): String =
    context.assets.open(asset).bufferedReader().use { it.readText() }

/** 适配脚本要用户确认、填写或选择时的弹窗。 */
@Composable
internal fun JwQuestionDialog(question: JwQuestion, session: JwScriptSession) = key(question) {
    var text by remember { mutableStateOf((question as? JwQuestion.Input)?.initial.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    OriginAlertDialog(
        onDismissRequest = session::cancel,
        useLaunchOrigin = false,
        title = { Text(question.title) },
        text = {
            when (question) {
                is JwQuestion.Alert -> LazyColumn(Modifier.heightIn(max = 320.dp)) { item { Text(question.text) } }
                is JwQuestion.Input -> AppTextField(text, { text = it.take(100); error = null }, singleLine = true,
                    label = { Text(error ?: question.text) }, isError = error != null, modifier = Modifier.fillMaxWidth())
                is JwQuestion.Choice -> LazyColumn(Modifier.heightIn(max = 320.dp),
                    state = rememberLazyListState(question.selected.coerceIn(question.items.indices))) {
                    itemsIndexed(question.items) { index, item ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable(role = Role.RadioButton) { session.choose(index) }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(index == question.selected, onClick = null)
                            Text(item)
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (question) {
                is JwQuestion.Alert -> TextButton(onClick = session::confirm) { Text(question.confirm) }
                is JwQuestion.Input -> TextButton(onClick = { session.submit(text) { error = it } }) { Text("确定") }
                is JwQuestion.Choice -> Unit
            }
        },
        dismissButton = { TextButton(onClick = session::cancel) { Text("取消") } },
    )
}
