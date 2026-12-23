package cn.tonglu.app.ui

import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import cn.tonglu.app.data.CaptchaDto
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 松手提交拼图后的结果 */
internal sealed interface PuzzleResult {
    /** 拼对了，关掉弹窗 */
    data object Passed : PuzzleResult
    /** 没对准，换一张留在弹窗里重试 */
    data object Mismatch : PuzzleResult
    /** 重拼也解决不了，关掉弹窗由调用方说明原因 */
    data class Failed(val detail: String) : PuzzleResult
}

/** 拼图验证弹窗：松手即提交，拼对自动关闭，取消则什么也不做。 */
@Composable
internal fun PuzzleDialog(
    onLoad: suspend () -> CaptchaDto,
    onSubmit: suspend (id: String, position: String) -> PuzzleResult,
    onPassed: () -> Unit,
    onFailed: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var challenge by remember { mutableStateOf<CaptchaDto?>(null) }
    var deadline by remember { mutableLongStateOf(0L) }
    var generation by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var checking by remember { mutableStateOf(false) }
    var foreground by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh(reason: String? = null) {
        challenge = null
        position = 0
        notice = reason
        loading = true
        generation++
    }
    LaunchedEffect(generation) {
        try {
            val started = SystemClock.elapsedRealtime()
            val next = onLoad()
            deadline = started + next.expiresInSeconds * 1000L
            check(deadline > SystemClock.elapsedRealtime() && !next.piece.isNullOrBlank())
            challenge = next
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            challenge = null // 下方显示加载失败并提供重试
        } finally {
            loading = false
        }
    }
    LifecycleResumeEffect(Unit) {
        foreground = true
        onPauseOrDispose { foreground = false }
    }
    LaunchedEffect(challenge, checking, foreground) {
        if (challenge == null || checking || !foreground) return@LaunchedEffect
        delay((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        refresh("拼图已过期，换了一张新的")
    }

    OriginAlertDialog(
        onDismissRequest = onDismiss,
        dismissEnabled = !checking,
        title = { Text("安全验证") },
        text = {
            val current = challenge
            val board = remember(current) { decodePuzzle(current?.image) }
            val piece = remember(current) { decodePuzzle(current?.piece) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (checking) "正在验证…" else notice ?: "拖动滑块，将拼图对准缺口",
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                // 加载、失败和拼图占同样大小，换图时弹窗不跳动
                BoxWithConstraints(
                    Modifier.fillMaxWidth().aspectRatio(320f / 120f).clip(RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val widthPx = constraints.maxWidth
                    if (board != null && piece != null) {
                        Image(board, "拼图背景", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Image(piece, null, Modifier.align(Alignment.TopStart)
                            .offset { IntOffset((widthPx * position / 320f).roundToInt(), 0) }
                            .fillMaxWidth(52f / 320f).fillMaxHeight(), contentScale = ContentScale.FillBounds)
                    } else if (loading) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    else TextButton(onClick = { refresh() }) { Text("拼图加载失败，点击重试") }
                }
                Slider(
                    value = position.toFloat(),
                    onValueChange = { position = it.roundToInt(); notice = null },
                    onValueChangeFinished = finished@{
                        val target = challenge
                        if (target == null || checking || isClosing || position == 0) return@finished
                        if (SystemClock.elapsedRealtime() >= deadline) {
                            refresh("拼图已过期，换了一张新的")
                            return@finished
                        }
                        checking = true
                        scope.launch {
                            when (val result = onSubmit(target.id, position.toString())) {
                                PuzzleResult.Passed -> closeWith(onPassed)
                                PuzzleResult.Mismatch -> { refresh("没对准，换了一张，再试一次"); checking = false }
                                is PuzzleResult.Failed -> closeWith { onFailed(result.detail) }
                            }
                        }
                    },
                    valueRange = 0f..268f,
                    enabled = board != null && piece != null && !checking,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "拼图滑块" },
                )
            }
        },
        confirmButton = { TextButton(enabled = !loading && !checking, onClick = { refresh() }) { Text("换一张") } },
        dismissButton = { TextButton(enabled = !checking, onClick = this::dismiss) { Text("取消") } },
    )
}

private fun decodePuzzle(data: String?): ImageBitmap? {
    if (data == null) return null
    return try {
        val bytes = Base64.decode(data.substringAfter(','), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: IllegalArgumentException) {
        null // 调用方显示加载失败并提供重试
    }
}
