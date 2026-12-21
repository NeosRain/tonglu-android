package cn.tonglu.app.ui.learning

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FlashcardScreen(store: CourseBankStore, saved: SavedBank, changed: () -> Unit, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val questions = remember { FlashcardDeck.cards(saved.bank).associateBy { it.id } }
    val deck = remember { FlashcardDeck(questions.keys.toList()) }
    var shown by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    CourseBankPage("闪卡 · ${saved.info.title}", { if (!busy) close() }) {
        val q = deck.current?.let(questions::getValue)
        if (q == null) {
            Text("本轮完成 · 共复习 $shown 次", Modifier.padding(24.dp), style = MaterialTheme.typography.titleLarge)
            Button(onClick = {
                deck.restart()
                shown = 0
            }) { Text("再刷一轮（全部）") }
            TextButton(onClick = close) { Text("返回刷题室") }
            return@CourseBankPage
        }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("已复习 $shown 次   ·   剩余 ${deck.remaining} 张", color = AppColors.TextSecondary)
            key(shown, flipped) {
                Surface(Modifier.weight(1f).fillMaxWidth().clickable(enabled = !busy) { flipped = !flipped },
                    shape = RoundedCornerShape(22.dp), color = AppColors.Surface, contentColor = AppColors.TextPrimary) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (saved.bank.concepts.isNotEmpty()) {
                            Text(if (flipped) "解释" else "概念", color = AppColors.AccentInk)
                            Text(if (flipped) q.reference.orEmpty() else q.prompt, style = MaterialTheme.typography.titleLarge)
                        } else {
                            Text("${courseTypes[q.type]}题", color = AppColors.AccentInk)
                            visibleMaterial(saved.bank, q)?.let { Text(it.content) }
                            Text(q.prompt, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            q.options.forEachIndexed { index, text ->
                                Text("${if (index < 26) 'A' + index else index + 1}    $text")
                            }
                            if (flipped) {
                                HorizontalDivider()
                                AnswerReference(q)
                            }
                        }
                    }
                }
            }
            error?.let { Text(it, color = AppColors.Danger) }
            Text(if (flipped) "你记住了吗？" else "点击翻面看答案",
                Modifier.align(Alignment.CenterHorizontally), color = AppColors.TextSecondary)
            if (flipped) RatingButtons(!busy) { rating ->
                if (busy) return@RatingButtons
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            store.practice.record(q.id, saved.info.id, saved.info.title, rating.chosen,
                                rating == SelfRating.KNOWN, "${saved.info.id}:${q.id}", mode = "flashcard")
                        }
                        deck.rate(rating)
                        shown++
                        flipped = false
                        error = null
                        changed()
                    } catch (e: Exception) {
                        error = "作答保存失败 · ${e.courseMessage()}"
                    } finally {
                        busy = false
                    }
                }
            } else Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
internal fun AnswerReference(q: CourseQuestion) {
    q.answerText().takeIf { it.isNotBlank() }?.let { Text("参考答案  $it", color = AppColors.AccentInk) }
    q.points.forEach { Text("• $it") }
    q.explanation?.let { Text(it, color = AppColors.TextSecondary) }
}

@Composable
internal fun RatingButtons(enabled: Boolean, selected: SelfRating? = null, rate: (SelfRating) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SelfRating.entries.forEach { rating ->
            val ink = when (rating) {
                SelfRating.UNKNOWN -> AppColors.Danger
                SelfRating.FUZZY -> AppColors.TextSecondary
                SelfRating.KNOWN -> AppColors.AccentInk
            }
            Button(onClick = { rate(rating) }, enabled = enabled, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ink.copy(alpha = .1f), contentColor = ink),
                contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text((if (rating == selected) "✓ " else "") + rating.label)
            }
        }
    }
}
