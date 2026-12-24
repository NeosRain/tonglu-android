package cn.tonglu.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.coursebank.CourseBankStore
import cn.tonglu.app.data.coursebank.findScheduleBanks
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.learning.courseGuestAccess
import cn.tonglu.app.ui.learning.courseMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal class StartActions(
    val pickSchool: () -> Unit, val importTimetable: () -> Unit, val login: () -> Unit,
    val dismiss: () -> Unit, val finish: () -> Unit,
)

/** 首次使用清单：选学校、导入课表、下载题库。做完或点叉之后不再出现。 */
@Composable
internal fun StartCard(owner: String, school: Boolean, courses: List<String>, canImport: Boolean, actions: StartActions) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guestSchool = courseGuestAccess(owner).schoolId
    val store = remember(owner) { CourseBankStore(context, owner) }
    val canSearch = owner != SessionStore.LOCAL_OWNER || guestSchool != null
    var attempt by remember { mutableIntStateOf(0) }
    var banks by remember(owner, guestSchool, courses) { mutableStateOf<BankStep>(BankStep.Waiting) }
    var progress by remember(owner, courses) { mutableStateOf<String?>(null) }
    LaunchedEffect(owner, guestSchool, school, courses, attempt) {
        if (!school || courses.isEmpty()) return@LaunchedEffect
        banks = if (!canSearch) BankStep.NeedLogin else {
            banks = BankStep.Waiting
            try {
                BankStep.Found(store.findScheduleBanks(courses, guestSchool).rows)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { BankStep.Failed(e.courseMessage()) }
        }
    }
    val guide = StartGuide(school, courses.isNotEmpty(), banks)
    val finish by rememberUpdatedState(actions.finish)
    LaunchedEffect(guide.finished) { if (guide.finished) finish() }
    fun download(step: BankStep.Found) {
        if (progress != null) return
        scope.launch {
            var rows = step.rows
            val pending = step.pending
            try {
                pending.forEachIndexed { index, row ->
                    progress = "${index + 1}/${pending.size}"
                    store.download(row.info, guestSchool)
                    rows = rows.map { if (it == row) it.copy(downloaded = true) else it }
                }
                banks = BankStep.Found(rows)
            } catch (e: CancellationException) { throw e } catch (e: Exception) { banks = BankStep.Failed(e.courseMessage()) }
            finally { progress = null }
        }
    }
    StartCardContent(guide, canImport, progress, actions, { attempt++ }, ::download)
}

@Composable
internal fun StartCardContent(
    guide: StartGuide, canImport: Boolean, progress: String?, actions: StartActions,
    retry: () -> Unit, download: (BankStep.Found) -> Unit,
) {
    AppSurface {
        Column(Modifier.padding(start = 16.dp, top = 6.dp, end = 6.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("开始使用", Modifier.weight(1f), color = AppColors.TextPrimary, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
                Text("${guide.done} / 3", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                IconButton(onClick = actions.dismiss) {
                    Icon(Icons.Outlined.Close, "关闭开始使用", tint = AppColors.TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
            LinearProgressIndicator(progress = { guide.done / 3f },
                modifier = Modifier.fillMaxWidth().padding(end = 10.dp, bottom = 6.dp).height(5.dp).clip(CircleShape),
                color = AppColors.Accent, trackColor = AppColors.ChipIdle, strokeCap = StrokeCap.Round,
                gapSize = 0.dp, drawStopIndicator = {})
            // 前两步都做完后只留最后一步，少占地方。
            if (!guide.school || !guide.timetable) {
                StartRow("选好学校", "空教室、社区和题库都会换成你们学校的", guide.school, "去选择", onClick = actions.pickSchool)
                StartRow("导入课表", if (canImport) "登录教务自动填好" else "从其他课表软件导入，或手动添加",
                    guide.timetable, "去导入", onClick = actions.importTimetable)
            }
            when (val step = guide.banks) {
                BankStep.Waiting -> StartRow("下载题库",
                    if (guide.school && guide.timetable) "正在找你这学期的课有没有题库…" else "有课表后自动帮你找", false, null) {}
                BankStep.NeedLogin -> StartRow("下载题库", "登录后按课表帮你找", false, "去登录", onClick = actions.login)
                is BankStep.Failed -> StartRow("下载题库", step.reason, false, "重试", onClick = retry)
                is BankStep.Found -> StartRow("${step.rows.size} 门课有题库", step.rows.joinToString("、") { it.name },
                    step.pending.isEmpty(), progress?.let { "下载中 $it" } ?: "全部下载", progress == null) { download(step) }
            }
        }
    }
}

@Composable
private fun StartRow(title: String, detail: String, done: Boolean, action: String?, enabled: Boolean = true, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = if (done) 40.dp else 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(Modifier.size(22.dp), shape = CircleShape, color = if (done) AppColors.Accent else Color.Transparent,
            border = if (done) null else BorderStroke(1.5.dp, AppColors.Divider)) {
            if (done) Icon(Icons.Outlined.Check, "已完成", tint = AppColors.OnAccent, modifier = Modifier.padding(4.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, color = if (done) AppColors.TextSecondary else AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            if (!done) Text(detail, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!done && action != null) TextButton(onClick = onClick, enabled = enabled) {
            Text(action, color = AppColors.AccentInk, fontWeight = FontWeight.SemiBold)
        }
    }
}
