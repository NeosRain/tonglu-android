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
 * 「完整课表」桌面部件：七天网格 + 上下滚动的 LazyColumn（不是被裁的静态缩略图）。
 *
 * ## 清晰度：位图按设备像素渲染（2026-10-18 修用户反馈）
 *
 * 旧实现把位图 scale 压到 2 以下（1200×2608@480 上为 1.61），Bitmap 被 Image(FillBounds)
 * 放大 1.87 倍 → 字发虚。现在 scale = 设备密度（bitmap px = 屏幕 px），预算不够才降级。
 * ## 高度：表头和页脚按内容测量，滚动区占满剩余空间。
 */
class WeekWidget : GlanceAppWidget() {
    // Use the host's actual viewport, avoiding unused space between fixed size buckets.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetNavigation.selection(context, id)
        val date = WidgetNavigation.date(initial.dayOffset)
        val snapshot = try { TodayWidgetSource.loadWeek(context, date) }
        catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w("WeekWidget", "课表读取失败：${error.javaClass.simpleName}")
            TodayWidgetSource.WeekSnapshot(WeekWidgetModel.build(emptyList(), null),
                ScheduleText.weekdayOf(date), hasData = false, weekStart = ScheduleText.weekStartMillis(date))
        }
        provideContent { GlanceTheme {
            WidgetNavigation.Observe(context, initial, snapshot, { TodayWidgetSource.loadWeek(context, it) }) { data, offset ->
                WeekContent(context, data, offset)
            }
        } }
    }

    companion object {
        val SMALL = DpSize(250.dp, 160.dp)
        val WIDE = DpSize(300.dp, 220.dp)
        val LARGE = DpSize(350.dp, 320.dp)
    }
}

@Composable
private fun WeekContent(context: Context, snapshot: TodayWidgetSource.WeekSnapshot, offset: Int) {
    val width = (LocalSize.current.width.value - 16f).coerceAtLeast(160f)
    val style = WidgetAppearanceStore.observe(context, "Week")
    val colors = widgetTextColors(style)
    val background = rememberWidgetBackground(context, "Week", style)
    val foreground = colors.primary.getColor(context)
    val empty = if (style.backgroundMode == WidgetBackgroundMode.Image) {
        Color.White.copy(alpha = .16f)
    } else {
        GlanceTheme.colors.surfaceVariant.getColor(context).copy(alpha = .32f)
    }
    val fallback = if (style.backgroundMode == WidgetBackgroundMode.Image) {
        Color.White.copy(alpha = .24f)
    } else {
        GlanceTheme.colors.surfaceVariant.getColor(context)
    }
    val display = context.resources.displayMetrics
    val bandCount = if (snapshot.hasData) (WeekGridArtwork.rows(snapshot) + 1) / 2 else 0
    // Exact 会把桌面提供的多个尺寸合成一份 RemoteViews，位图预算是整份共用。
    val layouts = if (android.os.Build.VERSION.SDK_INT >= 31) {
        maxOf(3, LocalAppWidgetOptions.current.getParcelableArrayList<android.util.SizeF>(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES)?.size ?: 0)
    } else 3
    // 按设备像素 1:1 渲染（模糊的根因与预算见 WeekGridArtwork.scaleFor）。
    val bitmapScale = WeekGridArtwork.scaleFor(
        width, bandCount, display.widthPixels, display.heightPixels, display.density, layouts,
        backgroundBytes = background?.let { it.width.toLong() * it.height * 4L } ?: 0L,
    )
    val bands = remember(snapshot, width, foreground, empty, fallback, bitmapScale) {
        if (!snapshot.hasData) emptyList() else (0 until bandCount).map {
            WeekGridArtwork.band(snapshot, it, width, foreground, empty, fallback, bitmapScale)
        }
    }
    Column(GlanceModifier.fillMaxSize().widgetAppearance(context, "Week", style, background)
        .clickable(actionStartActivity(widgetOpenAppIntent(context))).padding(8.dp)) {
        val title = when (val week = snapshot.week) { null -> "完整课表"; 0 -> "还没开学"; else -> "第${week}周" }
        WidgetDateHeader(title, "week", offset, colors)
        Row(GlanceModifier.fillMaxWidth().padding(bottom = 5.dp)) {
            Spacer(GlanceModifier.width(WeekGridArtwork.GUTTER_DP.dp))
            (1..7).forEach { day ->
                val today = offset == 0 && day == snapshot.todayWeekday
                Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (today) "今天" else ScheduleText.shortWeekday(day).removePrefix("周"),
                        style = TextStyle(color = if (today) colors.accent else colors.primary,
                            fontSize = 10.sp), maxLines = 1)
                    Text(ScheduleText.dateLabel(day, snapshot.weekStart).removeSuffix("日").replace("月", "/"),
                        style = TextStyle(color = colors.secondary, fontSize = 8.sp), maxLines = 1)
                }
            }
        }
        if (bands.isEmpty()) {
            Text("还没有课表", style = TextStyle(color = colors.primary, fontSize = 14.sp))
            Text("打开瓶盖校区导入课表", modifier = GlanceModifier.padding(top = 8.dp)
                .clickable(actionStartActivity(widgetOpenAppIntent(context))),
                style = TextStyle(color = colors.accent, fontSize = 12.sp))
            Spacer(GlanceModifier.defaultWeight())
        } else {
            // 让普通容器分配余高，避免 HyperOS 将直接带权重的集合量成零高。
            Box(GlanceModifier.fillMaxWidth().defaultWeight()) {
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    bands.forEachIndexed { index, bitmap ->
                        item(itemId = index.toLong()) {
                            val names = snapshot.grid.days.flatten().filter {
                                it.endRow >= index * 2 + 1 && it.startRow <= index * 2 + 2
                            }.joinToString { it.name }
                            Image(ImageProvider(bitmap), "第${index * 2 + 1}至${index * 2 + 2}节：$names",
                                modifier = GlanceModifier.fillMaxWidth().height(WeekGridArtwork.BAND_DP.dp)
                                    .clickable(actionStartActivity(widgetOpenAppIntent(context))),
                                contentScale = ContentScale.FillBounds)
                        }
                    }
                    if (snapshot.grid.dropped > 0) item {
                        Text("另有 ${snapshot.grid.dropped} 门课超出${WeekWidgetModel.MAX_PERIODS}节，请在应用查看",
                            style = TextStyle(color = colors.secondary, fontSize = 10.sp))
                    }
                }
            }
        }
        WidgetOpenFooter(context, colors)
    }
}

/** 桌面「添加小部件」列表的入口 */
class WeekWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        // 刷新走 TodayWidgetUpdater 的同一颗闹钟（原因同 CalendarWidgetReceiver）
        TodayWidgetUpdater.scheduleNext(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: android.appwidget.AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        TodayWidgetUpdater.scheduleNext(context)
    }
}
