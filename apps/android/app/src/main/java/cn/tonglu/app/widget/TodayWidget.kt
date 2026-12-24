package cn.tonglu.app.widget

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import cn.tonglu.app.data.ScheduleText
import kotlinx.coroutines.CancellationException

/**
 * 「今日课表」桌面部件：标题日期 + 可滚动的今日课表 + 竞赛/考试倒计时。
 *
 * ## 为什么是 SizeMode.Exact（2026-10-18 修用户反馈）
 *
 * 用户截图反馈两件事：课程被裁、切到明天后底部一大块空白。根因是**尺寸口径**：
 * Responsive 下 LocalSize.current 是「声明尺寸档」里离宿主最近的那个（例如宿主真实
 * 352×224dp，选中 180×210 档 → 列表按 210−50=160dp 排），于是列表既填不满卡片
 * （留一大块白），也放不下全部课程（超出宿主的部分被裁掉）。
 *
 * Exact 仍接收宿主尺寸变化。列表随父容器测量，避免沿用拉伸前的高度。
 */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetNavigation.selection(context, id)
        val date = WidgetNavigation.date(initial.dayOffset)
        val snapshot = try { TodayWidgetSource.load(context, date) }
        catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w("TodayWidget", "课表读取失败：${error.javaClass.simpleName}")
            TodayWidgetSource.empty(date)
        }
        provideContent { GlanceTheme {
            WidgetNavigation.Observe(context, initial, snapshot, { TodayWidgetSource.load(context, it) }) { data, offset ->
                TodayContent(context, data, offset)
            }
        } }
    }
    companion object {
        // 旧 Responsive 尺寸档：现在 sizeMode 是 Exact，这三档只剩单测在引用
        // （TodayWidgetLayoutTest 用它们验旧算术），保留是为了不悄悄删掉测试锚点。
        val SMALL = DpSize(180.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
        val TALL = DpSize(180.dp, 210.dp)
    }
}

@Composable
private fun TodayContent(context: Context, snapshot: TodayWidgetSource.Snapshot, offset: Int) {
    val style = WidgetAppearanceStore.observe(context, "Today")
    val colors = widgetTextColors(style)
    val background = rememberWidgetBackground(context, "Today", style)
    Column(GlanceModifier.fillMaxSize().widgetAppearance(context, "Today", style, background)
        .clickable(actionStartActivity(widgetOpenAppIntent(context))).padding(horizontal = 10.dp, vertical = 6.dp)) {
        val ongoing = (snapshot.state as? TodayWidgetModel.State.Courses)?.ongoing
        WidgetDateHeader(if (offset == 0 && ongoing != null) "正在上课" else "今天", "today", offset, colors)
        Text("${snapshot.dateLabel} ${snapshot.weekdayLabel}" + (snapshot.week?.takeIf { it > 0 }?.let { " · 第${it}周" } ?: ""),
            style = TextStyle(color = colors.secondary, fontSize = 10.sp), maxLines = 1)
        Spacer(GlanceModifier.height(TodayWidgetLayout.listGap))
        // 让普通容器分配余高，避免 HyperOS 将直接带权重的集合量成零高。
        Box(GlanceModifier.fillMaxWidth().defaultWeight()) {
            LazyColumn(GlanceModifier.fillMaxSize()) {
                if (snapshot.allRows.isEmpty()) item {
                    Text(if (!snapshot.hasData) "打开瓶盖校区导入课表" else "这一天没有课",
                        modifier = GlanceModifier.padding(vertical = 8.dp).clickable(actionStartActivity(widgetOpenAppIntent(context))),
                        style = TextStyle(color = colors.primary, fontSize = 13.sp))
                }
                snapshot.allRows.forEachIndexed { index, row -> item(itemId = index.toLong()) {
                    TodayCourse(context, row, snapshot.courseColors[row.name.trim()], offset == 0 && row == ongoing, colors)
                } }
                if (offset == 0 && snapshot.state is TodayWidgetModel.State.Rest) item {
                    val rest = snapshot.state
                    Column(GlanceModifier.fillMaxWidth()) {
                        Text("下一次 · ${rest.gapDays}天后 ${rest.weekdayLabel}",
                            style = TextStyle(color = colors.secondary, fontSize = 10.sp))
                        TodayCourse(context, rest.next, snapshot.courseColors[rest.next.name.trim()], colors = colors)
                    }
                }
                (if (offset == 0) snapshot.deadlines else emptyList()).forEach { deadline -> item {
                    Column(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        DeadlineRow(deadline, inline = true, colors = colors)
                    }
                } }
            }
        }
        WidgetOpenFooter(context, colors)
    }
}

@Composable
private fun TodayCourse(
    context: Context,
    row: TodayWidgetModel.Row,
    color: Int?,
    ongoing: Boolean = false,
    colors: WidgetTextColors,
) {
    val foreground = if (color != null) ColorProvider(Color.White) else colors.primary
    Column(GlanceModifier.fillMaxWidth().padding(bottom = TodayWidgetLayout.courseBottomGap)) {
        Column(GlanceModifier.fillMaxWidth().background(color?.let { ColorProvider(Color(it)) }
            ?: GlanceTheme.colors.surfaceVariant).widgetRounded(WIDGET_BLOCK_RADIUS)
            .clickable(actionStartActivity(widgetOpenAppIntent(context))).padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(row.name + if (ongoing) " · 正在上" else "", style = TextStyle(color = foreground, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 2)
            Text("${row.periods}节 · ${row.time}", style = TextStyle(color = foreground, fontSize = 10.sp), maxLines = 1)
            val place = cn.tonglu.app.ui.shortPlace(row.location) ?: row.teacher.orEmpty()
            if (place.isNotBlank()) Text(place, style = TextStyle(color = foreground, fontSize = 10.sp), maxLines = 1)
        }
    }
}

/** 桌面「添加小部件」列表的入口：系统靠这个 receiver 认识我们的部件 */
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    /**
     * 用户刚把部件拖到桌面上 —— 立刻排一次刷新。
     *
     * 不做这一步的后果：部件会一直显示**拖进来的那一刻**的画面，
     * 直到下一次系统碰巧刷新它（可能几小时）。用户第一眼看到的就是旧数据，
     * 直接判定「这功能坏了」。
     */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        TodayWidgetUpdater.scheduleNext(context)
    }

    /** 最后一个部件被移除 —— 取消闹钟，别继续空转耗电 */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        TodayWidgetUpdater.cancel(context)
    }

    /**
     * 部件被 resize / 被系统要求更新 —— 重画一次。
     *
     * `R.drawable.ic_widget_preview` 对应的是选择器预览，不在这里。
     * 这里只负责让内容跟上（例如用户从 3×2 拉到 3×4，要能多显示几行）。
     */
    override fun onUpdate(
        context: Context,
        appWidgetManager: android.appwidget.AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        TodayWidgetUpdater.scheduleNext(context)
    }
}
