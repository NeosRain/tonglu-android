package cn.tonglu.app.ui.home

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.ClassroomApi
import cn.tonglu.app.data.ClassroomResults
import cn.tonglu.app.data.CourseDto
import cn.tonglu.app.data.Holidays
import cn.tonglu.app.data.ScheduleBoard
import cn.tonglu.app.data.ScheduleText
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.classroom.ClassroomPeriodSelection
import cn.tonglu.app.ui.classroom.ClassroomQuery
import cn.tonglu.app.ui.classroom.campusDates
import cn.tonglu.app.ui.classroom.classroomBuildingLayout
import cn.tonglu.app.ui.classroom.emptyState
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.shortPlace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Calendar
import top.yukonga.miuix.kmp.basic.Text

internal data class TomorrowFirstLesson(val course: CourseDto?, val holiday: Boolean)

/** 明天的第一节课；结果只用于卡片展示，不改变任何课表/提醒状态。 */
internal fun tomorrowFirstLesson(courses: List<CourseDto>, termStart: String?, now: Long): TomorrowFirstLesson {
    val tomorrow = ScheduleText.plusDays(now, 1)
    if (Holidays.isHoliday(tomorrow)) return TomorrowFirstLesson(course = null, holiday = true)
    val weekday = (Calendar.getInstance().apply { timeInMillis = tomorrow }.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
    return TomorrowFirstLesson(
        course = ScheduleBoard.ofDay(courses, weekday, ScheduleText.weekOf(termStart, tomorrow)).firstOrNull(),
        holiday = false,
    )
}

/** 空教室页面的「现在」查询口径不变：只统计直接空闲 / 大概率空闲的教室。 */
internal fun classroomFreeCount(results: ClassroomResults): Int? {
    if (results.emptyState() != null) return null
    return results.buildings.orEmpty().sumOf { classroomBuildingLayout(it.rooms.orEmpty()).freeCount }
}

@Composable
internal fun HomeQuickCards(
    courses: List<CourseDto>,
    termStart: String?,
    todayEpochDay: Long,
    freeRooms: Int?,
    onOpenClassroom: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        EmptyClassroomCard(Modifier.weight(1f).heightIn(min = 92.dp), freeRooms, onOpenClassroom)
        TomorrowFirstCard(Modifier.weight(1f).heightIn(min = 92.dp), courses, termStart, todayEpochDay)
    }
}

internal class HomeFreeRooms(private val api: ClassroomApi) {
    private val requests = Mutex()
    var count by mutableStateOf<Int?>(null)
        private set

    suspend fun refresh() = requests.withLock {
        count = try {
            val (today, _) = campusDates()
            classroomFreeCount(ClassroomQuery(today, ClassroomPeriodSelection(), null, false).run(api))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Log.w("HomeClassroom", "当前时段空教室数量加载失败（${error.javaClass.simpleName}）")
            null
        }
    }
}

@Composable
internal fun rememberHomeFreeRooms(active: Boolean): HomeFreeRooms {
    val freeRooms = remember { HomeFreeRooms(ApiFactory.createService(ClassroomApi::class.java)) }
    // 只在卡片可见时进入首页或下拉刷新，不做后台轮询。
    LaunchedEffect(active) { if (active) freeRooms.refresh() }
    return freeRooms
}

@Composable
private fun EmptyClassroomCard(modifier: Modifier, freeRooms: Int?, onOpen: () -> Unit) {
    AppSurface(modifier, onClick = onOpen) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("空教室 · 现在", color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1)
            Text(freeRooms?.let { "$it 间" } ?: "点此查看", color = AppColors.TextPrimary,
                fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("当前时段空闲", color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun TomorrowFirstCard(
    modifier: Modifier, courses: List<CourseDto>, termStart: String?, todayEpochDay: Long,
) {
    // todayEpochDay 跨天时让 remember 失效，卡片跟着换到新的一天。
    val first = remember(courses, termStart, todayEpochDay) {
        tomorrowFirstLesson(courses, termStart, System.currentTimeMillis())
    }
    AppSurface(modifier) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("明天首节", color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1)
            when {
                first.holiday -> Text("明天放假", color = AppColors.TextPrimary,
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                first.course == null -> Text(
                    if (courses.isEmpty()) "还没导入课表" else "明天没有课",
                    color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                )
                else -> {
                    Text(first.course.name, color = AppColors.TextPrimary, fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(
                            first.course.timeText().replace('-', '–').takeIf(String::isNotBlank),
                            shortPlace(first.course.location),
                        ).joinToString(" · "),
                        color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
