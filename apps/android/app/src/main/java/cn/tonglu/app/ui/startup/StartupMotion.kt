package cn.tonglu.app.ui.startup

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.withFrameMillis
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

internal const val StartupWordmarkMs = 300
internal const val StartupTossMs = 120
internal const val StartupLandingMs = 700
internal const val StartupMorphMs = 850
internal const val StartupDurationMs = 1000

// 系统启动图会放大字标。让同一层字标连续收至瓶盖落点，避免双色字标重叠。
internal fun startupMarkScale(systemHandoff: Boolean, fraction: Float): Float {
    val start = if (systemHandoff) 1.35f else .9f
    return start + (1f - start) * fraction
}

// 字标、静态黄点和飞行共用开屏向量的视口。
internal const val StartupViewportWidth = 57f
internal const val StartupViewportHeight = 34f
internal const val StartupDotRadius = 3f
internal const val StartupCapRadius = 5.5f
internal val StartupDotCenter = StartupPoint(52.8f, 3.5f)

private const val WordmarkLeft = 2f
private const val WordmarkRight = 53f
private const val WordmarkTop = 5.143f
private const val WordmarkBottom = 31.857f
private val tossStart = StartupPoint(
    WordmarkLeft + .4f * (WordmarkRight - WordmarkLeft),
    WordmarkBottom + StartupCapRadius,
)
private val apexY = WordmarkTop - .6f * (WordmarkBottom - WordmarkTop)
private val rise = sqrt(tossStart.y - apexY)
private val fall = sqrt(StartupDotCenter.y - apexY)
internal val startupTossApex = rise / (rise + fall)

internal data class StartupPoint(val x: Float, val y: Float)

internal data class StartupCapFrame(
    val center: StartupPoint,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotation: Float = 300f,
    val dotFraction: Float = 0f,
    val backShade: Float = 0f,
)

internal fun startupMotionEnabled(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && ValueAnimator.areAnimatorsEnabled()

internal fun startupMotionDurationMs(systemEnabled: Boolean, appEnabled: Boolean): Int =
    if (systemEnabled && appEnabled) StartupDurationMs else 0

internal fun startupSettled(visible: Boolean, idle: Boolean): Boolean = !visible && idle

internal fun startupExitMillis(completed: Boolean, skipped: Boolean): Int =
    if (completed && !skipped) 180 else 0

internal fun startupWordmarkFraction(elapsedMs: Int): Float =
    FastOutSlowInEasing.transform((elapsedMs.toFloat() / StartupWordmarkMs).coerceIn(0f, 1f))

internal fun startupTossPosition(fraction: Float): StartupPoint {
    val heightRoot = rise - (rise + fall) * fraction
    return StartupPoint(
        tossStart.x + (StartupDotCenter.x - tossStart.x) * fraction,
        apexY + heightRoot * heightRoot,
    )
}

internal fun startupCapFrame(elapsedMs: Int): StartupCapFrame? = when {
    elapsedMs < StartupTossMs -> null
    elapsedMs < StartupLandingMs -> {
        val flight = phaseFraction(elapsedMs, StartupTossMs, StartupLandingMs)
        val distanceToPeak = 2f * flight - 1f
        val scale = 1.15f - (if (flight < .5f) .45f else .15f) * distanceToPeak * distanceToPeak
        val flip = cos(4 * PI * flight).toFloat()
        StartupCapFrame(
            center = startupTossPosition(flight),
            scaleX = scale,
            scaleY = scale * flip,
            rotation = 300f * flight,
            backShade = .1f * (-flip).coerceAtLeast(0f),
        )
    }
    elapsedMs < StartupMorphMs -> {
        val bounce = phaseFraction(elapsedMs, StartupLandingMs, StartupMorphMs)
        // 先受力压扁，再离开落点，最后回到同一个圆心。
        val impact = (1f - bounce / .2f).coerceAtLeast(0f)
        val hop = ((bounce - .2f) / .8f).coerceAtLeast(0f)
        val lift = 4f * hop * (1f - hop) * (.15f * 2f * StartupCapRadius)
        StartupCapFrame(
            center = StartupDotCenter.copy(y = StartupDotCenter.y - lift),
            scaleX = 1f + .12f * impact,
            scaleY = 1f - .2f * impact,
        )
    }
    else -> StartupCapFrame(
        center = StartupDotCenter,
        dotFraction = FastOutSlowInEasing.transform(
            phaseFraction(elapsedMs, StartupMorphMs, StartupDurationMs).coerceAtMost(1f),
        ),
    )
}

private fun phaseFraction(elapsedMs: Int, startMs: Int, endMs: Int): Float =
    (elapsedMs - startMs).toFloat() / (endMs - startMs)

internal suspend fun playStartupMotion(durationMs: Int, onFrame: (Int) -> Unit) {
    val startedAt = withFrameMillis { it }
    var elapsed: Int
    do {
        elapsed = withFrameMillis { (it - startedAt).coerceAtMost(durationMs.toLong()).toInt() }
        onFrame(elapsed)
    } while (elapsed < durationMs)
}

internal data class StartupColors(val fill: androidx.compose.ui.graphics.Color, val ink: androidx.compose.ui.graphics.Color)

// 开屏只用品牌色：系统开屏是否交接都不能改字标或底色（#054 浅色配色下字标变黑）。
@Suppress("UNUSED_PARAMETER")
internal fun startupColors(systemHandoff: Boolean, brand: androidx.compose.ui.graphics.Color): StartupColors =
    StartupColors(fill = brand, ink = androidx.compose.ui.graphics.Color.White)
