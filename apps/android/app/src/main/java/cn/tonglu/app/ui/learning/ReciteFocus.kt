package cn.tonglu.app.ui.learning

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.OverlayLayerHost
import cn.tonglu.app.ui.components.BackButton
import kotlinx.coroutines.launch

/** 一道题的专属页：从点中的卡片放大出来，左右滑换题，返回时缩回当前这道题的卡片。 */
@Composable
internal fun ReciteFocus(
    items: List<ReciteItem>, focused: String?, kind: ReciteKind, testing: Boolean, opened: Map<String, Int>,
    ratings: Map<String, SelfRating>, busy: Boolean, error: String?, turned: suspend (String) -> Unit,
    reveal: (ReciteItem, Int) -> Unit, rate: (ReciteItem, SelfRating, suspend () -> Unit) -> Unit, close: () -> Unit,
) {
    OverlayLayerHost(onClose = { OverlayDismissGuard.arm(); close() }, dialog = true) { requestClose ->
        val scope = rememberCoroutineScope()
        val pager = rememberPagerState(items.indexOfFirst { it.id == focused }.coerceAtLeast(0)) { items.size }
        val onTurned by rememberUpdatedState(turned)
        LaunchedEffect(pager, items) {
            snapshotFlow { pager.settledPage }.collect { onTurned(items[it].id) }
        }
        val index = pager.currentPage
        Surface(Modifier.fillMaxSize().testTag("recite-focus"), color = AppColors.CanvasOpaque,
            contentColor = AppColors.TextPrimary) {
            Column(Modifier.safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 880.dp).fillMaxWidth().padding(start = 8.dp, end = 20.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onClick = requestClose, contentDescription = "返回")
                    Text("第 ${index + 1} / ${items.size} 题", fontWeight = FontWeight.Bold)
                    Text(items[index].chapter, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = AppColors.TextSecondary, fontSize = 13.sp)
                    ratings[items[index].id]?.takeIf { testing }?.let { Text(it.label, color = it.ink(), fontSize = 13.sp) }
                }
                error?.let { Text(it, Modifier.padding(horizontal = 20.dp), color = AppColors.Danger) }
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { items[it].id }) { page ->
                    val item = items[page]
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            QuizPrompt(item.prompt, style = LocalTextStyle.current.copy(
                                fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 32.sp))
                            if (item.extracted) Text("AI 整理", color = AppColors.TextSecondary, fontSize = 12.sp)
                            ReciteFigure(item.materialId)
                            HorizontalDivider(color = AppColors.Divider)
                            ReciteAnswer(item, kind, testing, if (testing) opened[item.id] ?: 0 else item.points.size, busy,
                                LocalTextStyle.current.copy(fontSize = 18.sp, lineHeight = 30.sp), 28.dp,
                                reveal = { reveal(item, it) }, rate = { rating ->
                                    rate(item, rating) {
                                        // 评完接着背下一题，最后一题评完就回列表。
                                        if (page + 1 < items.size) pager.animateScrollToPage(page + 1) else requestClose()
                                    }
                                })
                        }
                    }
                }
                Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(index - 1) } }, enabled = index > 0) {
                        Text("上一题")
                    }
                    TextButton(onClick = { scope.launch { pager.animateScrollToPage(index + 1) } },
                        enabled = index < items.lastIndex) { Text("下一题") }
                }
            }
        }
    }
}
