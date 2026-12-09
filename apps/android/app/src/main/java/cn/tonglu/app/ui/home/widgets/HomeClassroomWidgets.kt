package cn.tonglu.app.ui.home.widgets

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomMeta
import cn.tonglu.app.data.ClassroomResults
import cn.tonglu.app.data.PeriodTable
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.classroom.ClassroomEmptyState
import cn.tonglu.app.ui.classroom.ClassroomRoomState
import cn.tonglu.app.ui.classroom.campusZone
import cn.tonglu.app.ui.classroom.classroomDateFormat
import cn.tonglu.app.ui.classroom.emptyState
import cn.tonglu.app.ui.classroom.state
import cn.tonglu.app.ui.home.HomeExamCountdown
import cn.tonglu.app.ui.home.HomeExamSummary
import cn.tonglu.app.ui.launchOrigin
import cn.tonglu.app.ui.rememberLaunchSource
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.CancellationException

private const val MINUTE = 60_000L
private const val FREE_CACHE = 10 * MINUTE
private const val UNKNOWN_PERIOD_CACHE = 5 * MINUTE
private const val META_CACHE = 60 * MINUTE

private data class CampusRequest(val date: String, val period: Int?, val tick: Long)

internal data class HomeClassroomSummary(
    val count: Int,
    val building: String?,
    val emptyState: ClassroomEmptyState?,
)

internal fun ClassroomResults.homeSummary(): HomeClassroomSummary {
    val counts = buildings.orEmpty().map { building ->
        building.name to building.rooms.orEmpty().count {
            when (it.state()) {
                ClassroomRoomState.Free, ClassroomRoomState.LikelyFree -> true
                ClassroomRoomState.NoSchedule, ClassroomRoomState.Locked -> false
            }
        }
    }
    return HomeClassroomSummary(counts.sumOf { it.second }, counts.firstOrNull { it.second > 0 }?.first, emptyState())
}

private object HomeClassroomCache {
    val api by lazy { ApiFactory.createService(ClassroomApi::class.java) }
    var meta: Pair<CampusRequest, ClassroomMeta>? = null
    var free: Pair<CampusRequest, HomeClassroomSummary>? = null
}

internal class HomeWidgetResource<T>(initial: T?) {
    var value by mutableStateOf(initial)
    var failed by mutableStateOf(false)
    var attempt by mutableIntStateOf(0)
}

@Composable
private fun <T> rememberHomeWidgetResource(
    request: CampusRequest,
    initial: T?,
    load: suspend () -> T,
): HomeWidgetResource<T> {
    val resource = remember(request.date, request.period) { HomeWidgetResource(initial) }
    LaunchedEffect(request, resource.attempt) {
        resource.failed = false
        try {
            resource.value = load()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Log.w("HomeClassroomWidgets", "读取首页校园数据失败", failure)
            resource.value = null
            resource.failed = true
        }
    }
    return resource
}

@Composable
internal fun rememberHomeMinute(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(MINUTE - System.currentTimeMillis() % MINUTE)
            value = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
internal fun rememberHomeClassroomMeta(now: Long): HomeWidgetResource<ClassroomMeta> {
    val date = remember(now) { classroomDateFormat("yyyy-MM-dd").format(Date(now)) }
    val request = CampusRequest(date, null, now / META_CACHE)
    val cached = HomeClassroomCache.meta?.takeIf { it.first == request }?.second
    return rememberHomeWidgetResource(request, cached) {
        cached ?: HomeClassroomCache.api.meta().also { HomeClassroomCache.meta = request to it }
    }
}

@Composable
internal fun rememberHomeClassroomSummary(now: Long, meta: ClassroomMeta?): HomeWidgetResource<HomeClassroomSummary> {
    val date = remember(now) { classroomDateFormat("yyyy-MM-dd").format(Date(now)) }
    val period = remember(now, meta) {
        val clock = Calendar.getInstance(campusZone).apply { timeInMillis = now }
        val minute = clock.get(Calendar.HOUR_OF_DAY) * 60 + clock.get(Calendar.MINUTE)
        meta?.bigPeriods?.let { periods ->
            periods.firstOrNull { period ->
                period.end?.let(PeriodTable::parseMinutes)?.let { minute < it } == true
            }?.no ?: 0
        }
    }
    val request = CampusRequest(date, period, now / if (period == null) UNKNOWN_PERIOD_CACHE else FREE_CACHE)
    val cached = HomeClassroomCache.free?.takeIf { it.first == request }?.second
    return rememberHomeWidgetResource(request, cached) {
        cached ?: HomeClassroomCache.api.free(date, null, null, null, includeLabs = false).let { results ->
            val summary = results.homeSummary()
            val serverPeriod = results.from ?: if (results.dayOver == true) 0 else period
            val serverRequest = CampusRequest(date, serverPeriod, now / if (serverPeriod == null) UNKNOWN_PERIOD_CACHE else FREE_CACHE)
            HomeClassroomCache.free = serverRequest to summary
            summary
        }
    }
}

@Composable
internal fun ClassroomWidget(
    resource: HomeWidgetResource<HomeClassroomSummary>?,
    onOpen: () -> Unit,
) {
    val origin = rememberLaunchSource("home-classroom", 16.dp)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).launchOrigin(origin)
            .clickable(role = Role.Button) { origin.launch(onOpen) }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        WidgetCaption("空教室")
        val summary = resource?.value
        when {
            resource?.failed == true -> Text(
                "加载失败，点此重试", Modifier.clickable { resource.attempt++ },
                color = AppColors.Danger, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            summary == null -> WidgetCaption("正在查询…")
            else -> {
                val label = when (summary.emptyState) {
                    ClassroomEmptyState.NoTerm -> "暂无学期资料"
                    ClassroomEmptyState.OutOfTerm -> "非教学周"
                    ClassroomEmptyState.DayOver -> "今日时段已结束"
                    else -> "空闲 ${summary.count} 间"
                }
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                summary.building?.let { WidgetCaption(it) }
            }
        }
    }
}

@Composable
internal fun CalendarWidget(
    now: Long,
    resource: HomeWidgetResource<ClassroomMeta>?,
    size: HomeWidgetSize,
    exam: HomeExamCountdown?,
    onOpenCalendar: () -> Unit,
    onOpenExam: (cn.tonglu.app.data.exam.ExamEvent) -> Unit,
) {
    val (date, weekday) = remember(now) {
        val today = Date(now)
        classroomDateFormat("M月d日").format(today) to classroomDateFormat("EEEE").format(today)
    }
    val week = resource?.value?.currentWeek
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(date, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        WidgetCaption(when {
            week != null -> "$weekday · 第 $week 周"
            resource?.failed == true -> weekday
            resource?.value == null -> "$weekday · 周次加载中"
            else -> "$weekday · 非教学周"
        })
        if (resource?.failed == true) {
            Text("周次加载失败，点此重试", Modifier.clickable { resource.attempt++ },
                color = AppColors.Danger, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        if (size == HomeWidgetSize.MEDIUM) {
            HomeExamSummary(exam, onOpenCalendar, onOpenExam, showHeading = false)
        }
    }
}

@Composable
internal fun WidgetCaption(text: String, color: androidx.compose.ui.graphics.Color = AppColors.TextSecondary) {
    Text(text, color = color, style = MaterialTheme.typography.labelSmall,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}
