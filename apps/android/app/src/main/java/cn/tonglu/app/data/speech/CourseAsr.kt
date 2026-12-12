package cn.tonglu.app.data.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineParaformerModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal sealed interface CourseAsrEvent {
    data object Listening : CourseAsrEvent
    data object Processing : CourseAsrEvent
    data class Partial(val text: String) : CourseAsrEvent
    data class Level(val value: Float) : CourseAsrEvent
    data class Final(val text: String) : CourseAsrEvent
    data class Error(val message: String) : CourseAsrEvent
}

internal object CourseAsr {
    private const val TAG = "CourseAsr"
    private const val CHUNK_SAMPLES = COURSE_ASR_SAMPLE_RATE / 10
    private const val MAX_SAMPLES = COURSE_ASR_SAMPLE_RATE * (COURSE_ASR_MAX_MS.toInt() / 1000)
    private const val MIC_ERROR = "麦克风被占用或不可用"
    private const val PERMISSION_ERROR = "需要录音权限才能语音加课"

    // 只有持有 CourseAsrStore 的模型锁时才读取或释放缓存。
    private var recognizer: OfflineRecognizer? = null
    private var vadConfig: VadModelConfig? = null

    fun releaseModel() {
        recognizer?.release()
        recognizer = null
        vadConfig = null
    }

    fun listen(context: Context, finishRequested: () -> Boolean) = channelFlow {
        try {
            if (!OfflineVoiceSupport.isSupported(context)) {
                send(CourseAsrEvent.Error("此设备不支持离线语音识别"))
                return@channelFlow
            }
            CourseAsrStore.useModel(context) { dir ->
                withContext(Dispatchers.Default) {
                    val decoder = recognizer ?: createRecognizer(dir).also { recognizer = it }
                    val config = vadConfig ?: createVadConfig(dir).also { vadConfig = it }
                    val vad = Vad(config = config)
                    val waveform = try {
                        capture(context, vad, decoder, finishRequested) { send(it) }
                    } finally {
                        vad.release()
                    }
                    send(CourseAsrEvent.Final(if (waveform.isEmpty()) "" else decoder.transcribe(waveform)))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SecurityException) {
            Log.w(TAG, PERMISSION_ERROR, error)
            send(CourseAsrEvent.Error(PERMISSION_ERROR))
        } catch (error: CourseAsrInstallException) {
            send(CourseAsrEvent.Error(error.message.orEmpty()))
        } catch (error: MicException) {
            Log.w(TAG, MIC_ERROR, error)
            send(CourseAsrEvent.Error(MIC_ERROR))
        } catch (error: LinkageError) {
            Log.w(TAG, "无法加载离线识别引擎", error)
            send(CourseAsrEvent.Error("无法加载离线识别引擎"))
        } catch (error: Exception) {
            Log.w(TAG, "离线语音识别失败", error)
            send(CourseAsrEvent.Error("离线语音识别未完成，请重试"))
        }
    }

    private fun createRecognizer(dir: File) = OfflineRecognizer(
        config = OfflineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = COURSE_ASR_SAMPLE_RATE, featureDim = 80),
            modelConfig = OfflineModelConfig(
                paraformer = OfflineParaformerModelConfig(model = File(dir, CourseAsrModel.weights).path),
                tokens = File(dir, CourseAsrModel.tokens).path,
                numThreads = 2,
                provider = "cpu",
                modelType = "paraformer",
            ),
            decodingMethod = "greedy_search",
        ),
    )

    private fun createVadConfig(dir: File) = VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(
            model = File(dir, CourseAsrModel.vad).path,
            minSilenceDuration = COURSE_ASR_VAD_SILENCE_MS / 1000f,
            minSpeechDuration = 0.25f,
            threshold = 0.5f,
        ),
        sampleRate = COURSE_ASR_SAMPLE_RATE,
    )

    private suspend fun capture(
        context: Context,
        vad: Vad,
        decoder: OfflineRecognizer,
        finishRequested: () -> Boolean,
        emit: suspend (CourseAsrEvent) -> Unit,
    ): FloatArray = withContext(Dispatchers.IO) {
        val audio = FloatArray(MAX_SAMPLES)
        var sampleCount = 0
        var partial: Job? = null
        var lastPartial = ""
        var lastSpeechMs: Long? = null
        val recorder = createRecorder()
        val stopFromNotification = java.util.concurrent.atomic.AtomicBoolean()
        var activity: Long? = null
        try {
            try {
                recorder.startRecording()
            } catch (error: IllegalStateException) {
                throw MicException("无法开始录音", error)
            }
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw MicException("录音未启动")
            val started = SystemClock.elapsedRealtime()
            activity = cn.tonglu.app.notify.RecordingActivity.begin(context) { stopFromNotification.set(true) }
            var speaking = false
            var lastDecodeMs = 0L
            val pcm = ShortArray(CHUNK_SAMPLES)
            var pending = 0
            emit(CourseAsrEvent.Listening)
            while (sampleCount < audio.size &&
                !courseAsrShouldStop(SystemClock.elapsedRealtime() - started, lastSpeechMs, stopFromNotification.get() || finishRequested())
            ) {
                ensureActive()
                val count = recorder.read(pcm, pending, pcm.size - pending, AudioRecord.READ_NON_BLOCKING)
                if (count < 0) throw MicException("读取录音失败（$count）")
                pending += count
                if (pending < pcm.size) {
                    delay(20)
                    continue
                }
                val samples = courseAsrSamples(pcm, pending)
                samples.copyInto(audio, sampleCount)
                sampleCount += pending
                pending = 0

                vad.acceptWaveform(samples)
                val elapsedMs = SystemClock.elapsedRealtime() - started
                val detected = vad.isSpeechDetected()
                if (detected) lastSpeechMs = elapsedMs
                // Silero 需要累积一段静音才结束检测，扣掉这段已计过的时间。
                if (speaking && !detected) {
                    lastSpeechMs = (elapsedMs - COURSE_ASR_VAD_SILENCE_MS).coerceAtLeast(0)
                }
                speaking = detected
                while (!vad.empty()) vad.pop()
                emit(CourseAsrEvent.Level(courseAsrRms(samples)))

                if (courseAsrShouldDecodePartial(elapsedMs, lastDecodeMs, lastSpeechMs != null, partial?.isCompleted == false)) {
                    val snapshot = audio.copyOf(sampleCount)
                    lastDecodeMs = elapsedMs
                    partial = launch(Dispatchers.Default) {
                        val text = decoder.transcribe(snapshot)
                        if (text != lastPartial) {
                            lastPartial = text
                            emit(CourseAsrEvent.Partial(text))
                        }
                    }
                }
            }
            courseAsrSamples(pcm, pending).copyInto(audio, sampleCount)
            sampleCount += pending
        } finally {
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
            } finally {
                try { recorder.release() }
                finally { activity?.let { cn.tonglu.app.notify.RecordingActivity.end(context, it) } }
            }
        }
        emit(CourseAsrEvent.Processing)
        partial?.cancelAndJoin()
        // VAD 从未检测到说话时不解码：Paraformer 对静音和底噪会输出「的的的」之类的幻觉文字。
        if (lastSpeechMs == null) FloatArray(0) else audio.copyOf(sampleCount)
    }

    // 权限由课程弹窗在启动会话前申请。
    @SuppressLint("MissingPermission")
    private fun createRecorder(): AudioRecord {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minimum = AudioRecord.getMinBufferSize(COURSE_ASR_SAMPLE_RATE, channel, encoding)
        if (minimum <= 0) throw MicException("设备不支持语音识别的录音格式")
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                COURSE_ASR_SAMPLE_RATE, channel, encoding, maxOf(minimum, CHUNK_SAMPLES * 4),
            )
        } catch (error: IllegalArgumentException) {
            throw MicException("无法初始化录音", error)
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw MicException("录音初始化未完成")
        }
        return recorder
    }

    private fun OfflineRecognizer.transcribe(samples: FloatArray): String {
        val stream = createStream()
        return try {
            stream.acceptWaveform(samples, COURSE_ASR_SAMPLE_RATE)
            decode(stream)
            getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    private class MicException(message: String, cause: Throwable? = null) : IOException(message, cause)
}
