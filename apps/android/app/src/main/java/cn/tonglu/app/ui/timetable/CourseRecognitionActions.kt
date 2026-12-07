package cn.tonglu.app.ui.timetable

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import cn.tonglu.app.data.english.EnglishAiStore
import cn.tonglu.app.data.speech.CourseAsr
import cn.tonglu.app.data.speech.CourseAsrEvent
import cn.tonglu.app.data.speech.CourseAsrInstallException
import cn.tonglu.app.data.speech.CourseAsrModel
import cn.tonglu.app.data.speech.CourseAsrStore
import cn.tonglu.app.data.speech.OfflineVoiceSupport
import cn.tonglu.app.data.timetable.CourseRecognitionDraft
import cn.tonglu.app.data.timetable.recognizeCourseDraft
import cn.tonglu.app.ui.AppColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField

private const val MICROPHONE_PERMISSION = "需要录音权限才能语音加课"

private sealed interface CourseVoiceStage {
    data object Idle : CourseVoiceStage
    data object DownloadOffer : CourseVoiceStage
    data class Downloading(val percent: Int) : CourseVoiceStage
    data class DownloadFailed(val message: String) : CourseVoiceStage
    data object WaitingPermission : CourseVoiceStage
    data object Preparing : CourseVoiceStage
    data class Listening(val text: String = "", val level: Float = 0f) : CourseVoiceStage
    data object Processing : CourseVoiceStage
    data class Failed(val message: String) : CourseVoiceStage
}

@Composable
fun CourseRecognitionActions(onDraft: (CourseRecognitionDraft) -> Unit) {
    val context = LocalContext.current.applicationContext
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val currentOnDraft by rememberUpdatedState(onDraft)
    val finishRequested = remember { AtomicBoolean() }
    var source by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var manualEntry by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf<CourseVoiceStage>(CourseVoiceStage.Idle) }
    var voiceJob by remember { mutableStateOf<Job?>(null) }

    fun process(raw: String) {
        val input = raw.trim().take(3000)
        source = input
        notice = null
        busy = true
        scope.launch {
            try {
                val draft = recognizeCourseDraft(input, EnglishAiStore(context).load())
                currentOnDraft(draft)
                notice = draft.notice.ifBlank { "已提取 ${draft.fieldCount} 项，请逐项核对后保存。" }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("CourseRecognition", "Unable to extract course fields (${failure.javaClass.simpleName})")
                notice = "识别未完成，请重试或手动填写。"
            } finally {
                busy = false
            }
        }
    }

    suspend fun listen() {
        finishRequested.set(false)
        stage = CourseVoiceStage.Preparing
        CourseAsr.listen(context, finishRequested::get).collect { event ->
            when (event) {
                CourseAsrEvent.Listening -> stage = CourseVoiceStage.Listening()
                CourseAsrEvent.Processing -> stage = CourseVoiceStage.Processing
                is CourseAsrEvent.Partial -> (stage as? CourseVoiceStage.Listening)?.let {
                    stage = it.copy(text = event.text)
                }
                is CourseAsrEvent.Level -> (stage as? CourseVoiceStage.Listening)?.let {
                    stage = it.copy(level = event.value)
                }
                is CourseAsrEvent.Final -> if (event.text.isBlank()) {
                    stage = CourseVoiceStage.Failed("没有听清，请再说一次")
                } else {
                    stage = CourseVoiceStage.Idle
                    process(event.text)
                }
                is CourseAsrEvent.Error -> stage = CourseVoiceStage.Failed(event.message)
            }
        }
    }

    fun runVoice(block: suspend () -> Unit) {
        if (busy || voiceJob != null) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                block()
            } finally {
                voiceJob = null
            }
        }
        voiceJob = job
        job.start()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (stage == CourseVoiceStage.WaitingPermission) {
            if (granted) runVoice { listen() } else stage = CourseVoiceStage.Failed(MICROPHONE_PERMISSION)
        }
    }

    suspend fun startWithPermission() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            listen()
        } else {
            stage = CourseVoiceStage.WaitingPermission
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun requestVoice() {
        if (busy || voiceJob != null) return
        keyboard?.hide()
        notice = null
        runVoice {
            stage = CourseVoiceStage.Preparing
            val supported = withContext(Dispatchers.IO) { OfflineVoiceSupport.isSupported(context) }
            when {
                !supported -> stage = CourseVoiceStage.Failed("此设备不支持离线语音识别")
                !CourseAsrStore.isInstalled(context) -> stage = CourseVoiceStage.DownloadOffer
                else -> startWithPermission()
            }
        }
    }

    fun downloadModel() = runVoice {
        stage = CourseVoiceStage.Downloading(0)
        try {
            CourseAsrStore.download(context) { percent ->
                withContext(Dispatchers.Main) { stage = CourseVoiceStage.Downloading(percent) }
            }
        } catch (failure: IOException) {
            currentCoroutineContext().ensureActive()
            Log.w("CourseRecognition", "Unable to install offline ASR model", failure)
            stage = CourseVoiceStage.DownloadFailed(
                if (failure is CourseAsrInstallException) failure.message.orEmpty()
                else "无法下载或写入模型，请检查网络和可用存储空间。",
            )
            return@runVoice
        }
        startWithPermission()
    }

    fun cancelVoice() {
        voiceJob?.cancel()
        stage = CourseVoiceStage.Idle
    }

    if (manualEntry) {
        TextButton(onClick = { manualEntry = false }) { Text("语音或文字识别") }
        return
    }

    val canExtract = !busy && voiceJob == null &&
        (stage == CourseVoiceStage.Idle || stage is CourseVoiceStage.Failed)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CourseVoiceControls(
            stage = stage,
            enabled = !busy && voiceJob == null,
            onStart = ::requestVoice,
            onDownload = ::downloadModel,
            onFinish = { finishRequested.set(true) },
            onCancel = ::cancelVoice,
            onManualEntry = { cancelVoice(); manualEntry = true },
        )
        CourseRecognitionHint("例：高数，周三三四节，一到十六周，七教302，王老师")
        MiuixTextField(
            source, { source = it.take(3000) },
            label = "也可粘贴一门课的文字",
            modifier = Modifier.fillMaxWidth(),
        )
        if (source.isNotBlank()) {
            Button(onClick = { if (canExtract) process(source) }, enabled = canExtract) {
                Text(if (busy) "识别中…" else "识别文字")
            }
        }
        notice?.let { CourseRecognitionHint(it, announce = true) }
        CourseRecognitionHint("已配置 AI 时，提取的文字会发往所选服务商，可能产生费用。")
    }
}

@Composable
private fun CourseVoiceControls(
    stage: CourseVoiceStage,
    enabled: Boolean,
    onStart: () -> Unit,
    onDownload: () -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onManualEntry: () -> Unit,
) {
    when (stage) {
        CourseVoiceStage.Idle -> Button(
            onClick = onStart,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent),
        ) { Text("语音说课") }
        CourseVoiceStage.DownloadOffer -> {
            val megabytes = (CourseAsrModel.bytes / 1_000_000.0).roundToInt()
            CourseRecognitionHint("首次使用需下载离线识别模型（约 $megabytes MB），之后识别全程在手机上完成，不上传录音")
            CourseVoiceButtons("下载", onDownload, "取消", onCancel, enabled)
        }
        is CourseVoiceStage.Downloading -> {
            CourseRecognitionHint(if (stage.percent == 100) "正在校验并安装模型… 100%" else "正在下载模型… ${stage.percent}%")
            LinearProgressIndicator(
                progress = { stage.percent / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = AppColors.Accent,
                trackColor = AppColors.Divider,
            )
            TextButton(onClick = onCancel) { Text("取消下载") }
        }
        is CourseVoiceStage.DownloadFailed -> {
            CourseRecognitionHint(stage.message, announce = true)
            CourseVoiceButtons("重试", onDownload, "取消", onCancel, enabled)
        }
        CourseVoiceStage.WaitingPermission -> CourseRecognitionHint("正在等待录音权限…")
        CourseVoiceStage.Preparing, CourseVoiceStage.Processing -> {
            CourseRecognitionHint(if (stage == CourseVoiceStage.Preparing) "正在准备离线识别…" else "正在识别…", announce = true)
            TextButton(onClick = onCancel) { Text("取消") }
        }
        is CourseVoiceStage.Listening -> {
            Text(
                stage.text.ifBlank { "正在听…" },
                color = AppColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            LinearProgressIndicator(
                progress = { (stage.level * 4).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                color = AppColors.Accent,
                trackColor = AppColors.Divider,
            )
            CourseVoiceButtons("说完了", onFinish, "取消", onCancel)
        }
        is CourseVoiceStage.Failed -> {
            CourseRecognitionHint(stage.message, announce = true)
            CourseVoiceButtons("重试", onStart, "改为手动填写", onManualEntry, enabled)
        }
    }
}

@Composable
private fun CourseVoiceButtons(
    primary: String,
    onPrimary: () -> Unit,
    secondary: String,
    onSecondary: () -> Unit,
    enabled: Boolean = true,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onPrimary, enabled = enabled) { Text(primary) }
        TextButton(onClick = onSecondary) { Text(secondary) }
    }
}

@Composable
private fun CourseRecognitionHint(text: String, announce: Boolean = false) {
    Text(
        text,
        color = AppColors.TextSecondary,
        style = MaterialTheme.typography.bodySmall,
        modifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
    )
}
