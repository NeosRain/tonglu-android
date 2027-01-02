package cn.tonglu.app.ui.learning

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.AppColors

@Composable
internal fun ReciteFigure(materialId: String?) {
    // 跨课程错题集使用「题库号:材料号」，题库号本身也可能带冒号。
    if (materialId?.substringAfterLast(':') != "figure-orbit-elements") return
    var enlarged by rememberSaveable { mutableStateOf(false) }
    val image = painterResource(R.drawable.orbit_elements)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Image(image, "卫星轨道参数示意图", Modifier.widthIn(max = 480.dp).fillMaxWidth()
            .aspectRatio(480f / 434f).clickable(onClickLabel = "放大示意图") { enlarged = true })
    }
    if (enlarged) CourseBankPage("卫星轨道参数示意图", { enlarged = false }) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
            Image(image, "卫星轨道参数示意图", Modifier.width(560.dp).aspectRatio(480f / 434f))
        }
    }
}

@Composable
internal fun ReciteDraw(
    rows: List<ReciteItem>, sections: List<ReciteSection>, kind: ReciteKind, chapter: String?,
    onlyMissed: Boolean, busy: Boolean, error: String?,
    rate: (ReciteItem, SelfRating, suspend () -> Unit) -> Unit, close: () -> Unit,
) {
    val pool = remember(sections) { Recite.pool(sections) }
    var count by rememberSaveable { mutableStateOf(minOf(10, pool.size).toString()) }
    // 只保存本轮题号和已成功落盘的分数。筛选列表会在自评后缩短，从完整题型还原题目。
    var ids by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var scores by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    val byId = remember(rows) { rows.associateBy { it.id } }
    val current = ids.getOrNull(scores.size)?.let(byId::get)
    fun start(items: List<ReciteItem>, size: Int) {
        ids = ArrayList(items.shuffled().take(size).map { it.id })
        scores = arrayListOf()
        revealed = false
    }
    CourseBankPage("随机抽背", { if (!busy) close() }, actions = {
        TextButton(onClick = close, enabled = !busy) {
            Text(if (current == null) "返回列表" else "退出抽背", color = AppColors.AccentInk)
        }
    }) {
        Column(Modifier.fillMaxSize().testTag("draw-round").padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val range = current?.chapter ?: chapter ?: "全部章节"
                val filter = if (onlyMissed) " · 只看没背会的" else ""
                Text("${kind.title} · $range$filter", Modifier.weight(1f), color = AppColors.TextSecondary)
                if (current != null) Text("${scores.size + 1} / ${ids.size}", fontWeight = FontWeight.Bold)
            }
            when {
                ids.isEmpty() && pool.isEmpty() -> Text("当前范围没有可抽背的题")
                ids.isEmpty() -> {
                    val amount = count.toIntOrNull()
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("可抽 ${pool.size} 题", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        OutlinedTextField(value = count, onValueChange = { count = it },
                            modifier = Modifier.fillMaxWidth().testTag("draw-count"), singleLine = true,
                            label = { Text("抽背题数") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = amount == null || amount < 1)
                        Text(when {
                            amount == null || amount < 1 -> "请输入正整数"
                            amount > pool.size -> "本轮将抽取全部 ${pool.size} 题"
                            else -> "每题只抽一次，结束后可重练没记住的题。"
                        }, color = AppColors.TextSecondary)
                    }
                    Button(onClick = { start(pool, count.toInt()) }, enabled = amount != null && amount > 0,
                        modifier = Modifier.fillMaxWidth()) { Text("开始抽背") }
                }
                current != null -> {
                    LinearProgressIndicator(progress = { (scores.size + 1f) / ids.size }, modifier = Modifier.fillMaxWidth(),
                        color = AppColors.Accent, trackColor = AppColors.ChipIdle)
                    key(current.id) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            QuizPrompt(current.prompt, style = LocalTextStyle.current.copy(
                                fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 30.sp))
                            if (current.extracted) Text("AI 整理", color = AppColors.TextSecondary)
                            ReciteFigure(current.materialId)
                            if (revealed) {
                                HorizontalDivider(color = AppColors.Divider)
                                current.points.forEach { QuizAnswer(it, style = LocalTextStyle.current.copy(
                                    fontSize = 17.sp, lineHeight = 26.sp)) }
                            }
                        }
                    }
                    if (error != null) Text(error, color = AppColors.Danger)
                    if (!revealed) {
                        Button(onClick = { revealed = true }, modifier = Modifier.fillMaxWidth()) { Text("查看答案") }
                    } else RatingButtons(!busy) { rating ->
                        rate(current, rating) {
                            scores = ArrayList(scores).apply { add(rating.chosen) }
                            revealed = false
                        }
                    }
                }
                scores.size != ids.size -> Text("题库已更新，请返回列表重新抽背。")
                else -> {
                    val missed = Recite.missed(ids.zip(scores).associate { (id, value) ->
                        id to SelfRating.entries.first { it.chosen == value }
                    }).mapNotNull(byId::get)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Text("本轮完成 ${scores.size} 题", fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        SelfRating.entries.forEach { rating ->
                            Text("${rating.label} ${scores.count { it == rating.chosen }}", color = rating.ink(), fontSize = 18.sp)
                        }
                    }
                    if (missed.isNotEmpty()) {
                        Button(onClick = { start(missed, missed.size) }, modifier = Modifier.fillMaxWidth()) {
                            Text("重练未记住的 ${missed.size} 题")
                        }
                    } else Button(onClick = close, modifier = Modifier.fillMaxWidth()) { Text("完成") }
                }
            }
        }
    }
}
