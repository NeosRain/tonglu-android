package cn.tonglu.app.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.coursebank.CourseBankStore
import cn.tonglu.app.data.exam.ExamStore
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppPalette
import cn.tonglu.app.ui.pullrefresh.FloorSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val floorColors = AppPalette.Alipay.colors(true)
private val blue = AppPalette.Alipay.colors(false).accentInk
internal val floorInk = lerp(floorColors.canvas, blue, .32f)
internal val floorGradient = Brush.verticalGradient(listOf(floorInk, lerp(floorColors.canvas, blue, .09f)))

private val orange = Color(0xFFDF751C)
private val purple = Color(0xFF8352EB)
private val teal = Color(0xFF079F91)

// 以墨色压暗渐变的亮端，让小字号白字也有足够对比度。
private fun tileGradient(color: Color, shade: Float = .08f): Brush {
    fun shaded(alpha: Float) = floorColors.canvas.copy(alpha = alpha).compositeOver(color)
    return Brush.linearGradient(listOf(shaded(shade), shaded(shade + .2f)))
}

private val statGradients = listOf(
    tileGradient(AppPalette.Alipay.colors(false).danger, .18f),
    tileGradient(orange, .24f),
    tileGradient(AppPalette.WeChat.colors(false).accent),
)
internal val practiceGradient = tileGradient(AppPalette.Alipay.colors(false).accent)
internal val flashGradient = tileGradient(purple)
internal val examGradient = tileGradient(teal, .22f)
internal val resumeGradient = tileGradient(blue)

internal data class FloorOverview(
    val stats: FloorStats = FloorStats(0, 0, "—"),
    val exams: List<FloorExam> = emptyList(),
)

@Composable
internal fun rememberFloorOverview(owner: String, exams: ExamStore, today: Long, active: Boolean): FloorOverview {
    val context = LocalContext.current
    val events by exams.events.collectAsState()
    var overview by remember(owner) { mutableStateOf(FloorOverview()) }
    LaunchedEffect(owner, today, active, events) {
        if (!active) return@LaunchedEffect
        overview = withContext(Dispatchers.IO) {
            val store = CourseBankStore(context, owner)
            val ids = store.downloadedIds()
            val history = if (ids.isEmpty()) emptyList() else store.practice.attempts()
            FloorOverview(quizFloorStats(history, ids, today), floorExams(events, today))
        }
    }
    return overview
}

@Composable
internal fun FloorHint(overview: FloorOverview, modifier: Modifier) {
    val hint = quizFloorHint(overview.stats.wrong, overview.exams.firstOrNull())
    Row(modifier.background(floorInk, RoundedCornerShape(12.dp))
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("⌄  下拉进入刷题室", color = floorColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        if (hint != null) {
            Spacer(Modifier.weight(1f))
            Text(hint, Modifier.padding(start = 8.dp),
                color = if (overview.stats.wrong > 0) floorColors.danger else floorColors.textSecondary,
                fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun HomeFloorSheet(
    safeTop: Dp,
    content: @Composable BoxScope.((FloorSink, FloorOverview) -> Unit) -> Unit,
) {
    var sink by remember { mutableStateOf(FloorSink(0f, 0f, 0f)) }
    var overview by remember { mutableStateOf(FloorOverview()) }
    Box(Modifier.fillMaxSize()) {
        if (sink.alpha > 0f) {
            Column(Modifier.fillMaxSize().graphicsLayer { alpha = sink.alpha }.background(floorGradient)
                .padding(top = safeTop + 8.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("刷题室", Modifier.weight(1f), color = floorColors.textPrimary,
                        fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    FloorPill("我的题库")
                }
                FloorStatsRow(overview.stats)
                Spacer(Modifier.height(14.dp))
                Text(if (sink.alpha == 1f) "↑ 松手进入刷题室" else "继续下拉进入刷题室",
                    color = floorColors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("短拉松手刷新，越线后推回可取消", color = floorColors.textSecondary, fontSize = 12.sp)
            }
        }
        // 普通顶栏和玻璃顶栏都在这一层，列表内部只保留一言的位移。
        Box(Modifier.fillMaxSize().graphicsLayer {
            translationY = sink.translationPx
            val radius = sink.radiusDp.dp
            shape = RoundedCornerShape(topStart = radius, topEnd = radius)
            clip = sink.alpha > 0f
            shadowElevation = 16.dp.toPx() * sink.alpha
        }.drawBehind {
            if (sink.alpha > 0f) drawRect(AppColors.CanvasOpaque)
        }) {
            content { next, data ->
                sink = next
                overview = data
            }
        }
    }
}

@Composable
internal fun FloorPill(title: String, onClick: (() -> Unit)? = null) {
    Box(Modifier.heightIn(min = 48.dp).then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)),
        contentAlignment = Alignment.Center) {
        Text(title, Modifier.background(floorColors.textPrimary.copy(alpha = .12f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp), color = floorColors.textPrimary,
            fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun FloorStatsRow(stats: FloorStats) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("今日错题" to stats.wrong.toString(), "连续刷题" to "${stats.streak} 天", "本周正确率" to stats.weekly)
            .forEachIndexed { index, (label, value) ->
                Column(Modifier.weight(1f).fillMaxHeight().background(statGradients[index], RoundedCornerShape(16.dp))
                    .padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text(value, color = floorColors.onAccent, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
                    Text(label, color = floorColors.onAccent, fontSize = 12.sp, lineHeight = 18.sp)
                }
            }
    }
}
