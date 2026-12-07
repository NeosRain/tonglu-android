package cn.tonglu.app.data.speech

import kotlin.math.sqrt

internal const val COURSE_ASR_SAMPLE_RATE = 16_000
internal const val COURSE_ASR_MAX_MS = 20_000L
internal const val COURSE_ASR_VAD_SILENCE_MS = 250L
private const val NO_SPEECH_TIMEOUT_MS = 5_000L
private const val END_SILENCE_MS = 1_200L
private const val PARTIAL_INTERVAL_MS = 800L

internal fun courseAsrSamples(pcm: ShortArray, count: Int): FloatArray =
    FloatArray(count) { pcm[it] / 32768f }

internal fun courseAsrRms(samples: FloatArray): Float =
    if (samples.isEmpty()) 0f else sqrt(samples.sumOf { it.toDouble() * it } / samples.size).toFloat()

internal fun courseAsrShouldStop(elapsedMs: Long, lastSpeechMs: Long?, finishRequested: Boolean): Boolean =
    finishRequested || elapsedMs >= COURSE_ASR_MAX_MS ||
        if (lastSpeechMs == null) elapsedMs >= NO_SPEECH_TIMEOUT_MS else elapsedMs - lastSpeechMs >= END_SILENCE_MS

internal fun courseAsrShouldDecodePartial(
    elapsedMs: Long,
    lastDecodeMs: Long,
    hasSpeech: Boolean,
    decoding: Boolean,
): Boolean = hasSpeech && !decoding && elapsedMs - lastDecodeMs >= PARTIAL_INTERVAL_MS
