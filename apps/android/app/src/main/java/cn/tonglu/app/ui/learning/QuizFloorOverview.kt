package cn.tonglu.app.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import cn.tonglu.app.data.coursebank.CourseBankStore
import cn.tonglu.app.data.coursebank.LastPractice
import cn.tonglu.app.data.exam.ExamStore
import cn.tonglu.app.ui.AppPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val floorColors = AppPalette.Alipay.colors(true)
private val blue = AppPalette.Alipay.colors(false).accentInk
internal val floorInk = lerp(floorColors.canvas, blue, .32f)
internal val floorGradient = Brush.verticalGradient(listOf(floorInk, lerp(floorColors.canvas, blue, .09f)))

internal data class FloorOverview(
    val stats: FloorStats = FloorStats(0, 0, "—"),
    val last: LastPractice? = null,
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
            FloorOverview(quizFloorStats(history, ids, today), store.lastPractice?.available(ids), floorExams(events, today))
        }
    }
    return overview
}

@Composable
internal fun FloorHint(overview: FloorOverview, modifier: Modifier) {
    val hint = quizFloorHint(overview.stats.wrong, overview.exams.firstOrNull())
    Row(modifier.background(floorInk, RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp))
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("⌄  下拉进入 刷题室", color = floorColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        Text(hint, color = floorColors.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun FloorPreview(overview: FloorOverview, ready: Boolean) {
    Column(Modifier.fillMaxSize().background(floorGradient).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceEvenly) {
        Text("刷题室", color = floorColors.textPrimary, style = MaterialTheme.typography.titleLarge)
        overview.last?.let {
            Text("继续上次   ${it.course} · ${it.position}", color = floorColors.textSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("今日错题 ${overview.stats.wrong}    连续 ${overview.stats.streak} 天    本周正确率 ${overview.stats.weekly}",
            color = floorColors.textSecondary, fontSize = 13.sp)
        Text(if (ready) "↑ 松手进入刷题室" else "继续下拉进入刷题室", Modifier.align(Alignment.CenterHorizontally),
            color = floorColors.textPrimary, fontWeight = FontWeight.Bold)
    }
}
