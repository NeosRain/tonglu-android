package cn.tonglu.app.ui.learning

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.coursebank.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal val BankUpdate.detail get() = if (added == 0) "内容有修订" else "新增 $added 题"

internal class BankUpdateQueue(
    private val scope: CoroutineScope,
    private val download: suspend (BankUpdate) -> SavedBank,
    private val showError: (String) -> Unit,
) {
    var progress by mutableStateOf<String?>(null)
        private set
    val busy get() = progress != null
    private val failures = mutableStateMapOf<String, Int>()

    fun failed(update: BankUpdate) = failures[update.remote.id] == update.remote.version

    fun run(rows: List<BankUpdate>, start: ((SavedBank) -> Unit)? = null) {
        if (busy || rows.isEmpty()) return
        progress = "更新中 1/${rows.size}"
        scope.launch {
            try {
                rows.forEachIndexed { index, update ->
                    progress = "更新中 ${index + 1}/${rows.size}"
                    val saved = try {
                        download(update)
                    } catch (e: CancellationException) {
                        throw e // 页面已离开，不算更新失败，也不再打开练习
                    } catch (e: Exception) {
                        val reason = e.courseMessage()
                        failures[update.remote.id] = update.remote.version
                        if (rows.size == 1) showError(reason)
                        start?.invoke(update.local)
                        return@forEachIndexed
                    }
                    failures.remove(update.remote.id)
                    start?.invoke(saved)
                }
            } finally {
                progress = null
            }
        }
    }
}

@Composable
internal fun BankUpdateBar(updates: List<BankUpdate>, queue: BankUpdateQueue) {
    if (updates.isEmpty()) return
    val retry = updates.all(queue::failed)
    val added = updates.sumOf { it.added }
    FloorPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (retry) "${updates.size} 份没更新成功" else "${updates.size} 份题库有更新",
                    fontWeight = FontWeight.Bold)
                FloorLabel((if (added == 0) "内容有修订" else "新增 $added 题") + "，作答记录会保留")
            }
            Button(onClick = { queue.run(updates) }, enabled = !queue.busy,
                contentPadding = PaddingValues(horizontal = 14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = floorColors.accentInk, contentColor = floorColors.canvas)) {
                Text(queue.progress ?: if (retry) "重试" else "全部更新")
            }
        }
    }
}

internal class BankUpdatePrompt(val update: BankUpdate, val start: (SavedBank) -> Unit)

@Composable
internal fun rememberBankStart(
    store: CourseBankStore,
    updates: Map<String, BankUpdate>,
    confirm: (BankUpdatePrompt) -> Unit,
): (SavedBank, (SavedBank) -> Unit) -> Unit {
    var prompt by remember(store) { mutableStateOf<BankUpdatePrompt?>(null) }
    prompt?.let { request ->
        BankUpdateDialog(request, { prompt = null }) {
            prompt = null
            confirm(request)
        }
    }
    return { saved, start ->
        val update = updates[saved.info.id]
        if (update != null && store.markUpdatePrompt(update.remote)) {
            prompt = BankUpdatePrompt(update, start)
        } else start(saved)
    }
}

@Composable
private fun BankUpdateDialog(prompt: BankUpdatePrompt, dismiss: () -> Unit, confirm: () -> Unit) {
    val update = prompt.update
    AlertDialog(onDismissRequest = dismiss,
        title = { Text("这份题库有新版") },
        text = { Text("${update.local.info.courseName}${update.detail}。更新后作答记录和收藏都保留。") },
        dismissButton = { TextButton(onClick = { dismiss(); prompt.start(update.local) }) { Text("先继续刷") } },
        confirmButton = { Button(onClick = confirm) { Text("更新后再刷") } })
}
