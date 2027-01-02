package cn.tonglu.app.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.data.exam.ExamCountdown
import cn.tonglu.app.ui.AppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ReviewTab.color get() = when (this) {
    ReviewTab.Wrong -> Color(0xFFC93C44)
    ReviewTab.Favorite -> Color(0xFFA95F0E)
    ReviewTab.Mastered -> Color(0xFF1C7D4B)
}

/** 按钮文案：不选课程就是全部重练。 */
internal fun reviewTitle(tab: ReviewTab, course: String?, count: Int) = when {
    course != null -> "练「$course」$count 道${tab.title}"
    tab == ReviewTab.Mastered -> "再练全部 $count 道已掌握"
    else -> "重练全部 $count 道${tab.title}"
}

private fun answeredDay(time: Long): String {
    val today = ExamCountdown.todayEpochDay(fixedUtcPlus8 = false)
    return when (today - ExamCountdown.todayEpochDay(time, fixedUtcPlus8 = false)) {
        0L -> "今天"
        1L -> "昨天"
        else -> SimpleDateFormat("M月d日", Locale.CHINA).format(Date(time))
    }
}

/** 刷题室首页入口。 */
@Composable
internal fun ReviewBookEntry(book: ReviewBook, open: (ReviewTab) -> Unit) {
    Column(Modifier.fillMaxWidth().background(floorColors.textPrimary.copy(alpha = .075f), RoundedCornerShape(16.dp))
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("复习本", color = floorColors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (tab in listOf(ReviewTab.Wrong, ReviewTab.Favorite)) {
                Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(tab.color)
                    .clickable { open(tab) }.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(tab.title, Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
                    Text("${book.pick(tab).size} 题  ›", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun ReviewBookPage(book: ReviewBook, initial: ReviewTab, close: () -> Unit,
                            removeFavorite: (ReviewItem) -> Unit, start: (ReviewSet) -> Unit) {
    var tab by remember { mutableStateOf(initial) }
    var chosen by remember { mutableStateOf<String?>(null) }
    val courses = remember(book, tab) { book.courses(tab) }
    // 换分类或练完后这门课可能已经没题，退回全部课程。
    val course = chosen?.takeIf { name -> courses.any { it.first == name } }
    val rows = remember(book, tab, course) { book.pick(tab, course) }
    CourseBankPage("复习本", close) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QuizFilterPill("全部课程 ${book.pick(tab).size}", course == null) { chosen = null }
            courses.forEach { (name, count) -> QuizFilterPill("$name $count", course == name) { chosen = name } }
        }
        Row(Modifier.weight(1f).padding(start = 12.dp, top = 4.dp)) {
            Surface(Modifier.weight(1f).fillMaxHeight(), color = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary,
                shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp), shadowElevation = 1.dp) {
                if (rows.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(when (tab) {
                        ReviewTab.Wrong -> "还没有错题。答错的题会自动记在这里，蒙对的也可以手动加入。"
                        ReviewTab.Favorite -> "还没有收藏。做题时点右上角「…」可以收藏。"
                        ReviewTab.Mastered -> "错题重练答对后，会移到这里。"
                    }, color = AppColors.TextSecondary)
                } else key(tab, course) {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                        items(rows, key = { it.key }) { item ->
                            ReviewEntry(item, tab, removeFavorite)
                            HorizontalDivider(color = AppColors.Divider)
                        }
                    }
                }
            }
            Column(Modifier.width(46.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReviewTab.entries.forEach { option -> Bookmark(option, book.pick(option).size, option == tab) { tab = option } }
            }
        }
        Button(onClick = {
            start(ReviewSet(if (course == null) "重练${tab.title}" else "$course · ${tab.title}", rows))
        }, enabled = rows.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(12.dp).heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.OnAccent)) {
            Text(reviewTitle(tab, course, rows.size), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
    }
}

@Composable
private fun Bookmark(tab: ReviewTab, count: Int, selected: Boolean, click: () -> Unit) {
    Column(Modifier.width(if (selected) 46.dp else 38.dp).clip(RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
        .background(tab.color.copy(alpha = if (selected) 1f else .72f))
        .selectable(selected, role = Role.Tab, onClick = click)
        .semantics { contentDescription = "${tab.title} $count" }.padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            tab.title.forEach { Text("$it", color = Color.White, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold) }
            Text("$count", Modifier.padding(top = 5.dp), color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ReviewEntry(item: ReviewItem, tab: ReviewTab, removeFavorite: (ReviewItem) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val q = item.question
    val last = item.last
    val right = q.rightText()
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(courseKinds[q.kind] ?: "未知", Modifier.background(AppColors.ChipIdle, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp), color = AppColors.TextSecondary, fontSize = 11.sp)
            Text(listOfNotNull(item.course, last?.let { answeredDay(it.answeredAt) }).joinToString(" · "), Modifier.weight(1f),
                color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.guessed) Text("蒙对加入", color = AppColors.Warning, fontSize = 12.sp)
            else if (item.wrongCount > 0) Text("错 ${item.wrongCount} 次", color = AppColors.Danger, fontSize = 12.sp)
        }
        if (open) {
            QuizPrompt(q.prompt, style = LocalTextStyle.current.copy(fontSize = 15.sp, lineHeight = 22.sp))
            ReciteFigure(q.materialId)
        } else Text(q.prompt, fontSize = 15.sp, lineHeight = 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        // 收藏的题可能还没做过，点开才显示答案。
        if (open || tab != ReviewTab.Favorite) {
            if (last != null && !last.correct) q.chosenText(last.chosen)?.let {
                Text(it, color = AppColors.Danger, fontSize = 13.sp,
                    textDecoration = if (it.startsWith("自评")) null else TextDecoration.LineThrough)
            }
            if (open && q.reference != null && right == q.reference) {
                Text("参考答案", color = AppColors.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                QuizAnswer(right, style = LocalTextStyle.current.copy(fontSize = 14.sp, lineHeight = 21.sp))
            } else if (right.isNotBlank()) Text("正确答案  $right", color = AppColors.AccentInk, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
        } else Text("点开看答案", color = AppColors.AccentInk, fontSize = 13.sp)
        if (open) {
            q.explanation?.let {
                QuizAnswer(it, style = LocalTextStyle.current.copy(fontSize = 13.sp, lineHeight = 20.sp), color = AppColors.TextSecondary)
            }
            if (tab == ReviewTab.Favorite) TextButton(onClick = { removeFavorite(item) }) { Text("取消收藏") }
        }
    }
}
