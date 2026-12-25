package cn.tonglu.app.ui.learning

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.MarkdownBody

/** 题干、材料：数据排成表格，小问分行。 */
@Composable
internal fun QuizPrompt(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current,
                        color: Color = Color.Unspecified) {
    val blocks = remember(text) { promptBlocks(text) }
    QuizBlocks(blocks, modifier, style, color)
}

/** 答案、解析：分步骤、分条，算式单独成行，结论标出来。 */
@Composable
internal fun QuizAnswer(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current,
                        color: Color = Color.Unspecified) {
    val blocks = remember(text) { answerBlocks(text) }
    QuizBlocks(blocks, modifier, style, color)
}

/** 得分点多半和参考答案重复，默认收起；没有参考答案时直接展开。 */
@Composable
internal fun QuizPoints(points: List<String>, collapsed: Boolean) {
    if (points.isEmpty()) return
    var open by remember(points) { mutableStateOf(!collapsed) }
    Text("得分点 ${points.size} 条  ${if (open) "▴" else "▾"}", Modifier.fillMaxWidth().clickable { open = !open }
        .padding(vertical = 6.dp), color = AppColors.AccentInk, fontSize = 14.sp)
    if (open) points.forEach { Marked("•", it, LocalTextStyle.current, Color.Unspecified) }
}

@Composable
private fun QuizBlocks(blocks: List<QuizBlock>, modifier: Modifier, style: TextStyle, color: Color) {
    if (blocks.size == 1) return QuizBlockView(blocks.single(), modifier, style, color)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { QuizBlockView(it, Modifier, style, color) }
    }
}

@Composable
private fun QuizBlockView(block: QuizBlock, modifier: Modifier, style: TextStyle, color: Color) {
    when (block) {
        is QuizBlock.Paragraph -> Text(marked(block.text), modifier, color = color, style = style)
        is QuizBlock.Rich -> MarkdownBody(block.markdown, modifier, textColor = AppColors.TextPrimary,
            mutedColor = AppColors.TextSecondary, accentColor = AppColors.AccentInk, showDocumentTitle = false)
        is QuizBlock.Table -> QuizTable(block, modifier)
        is QuizBlock.Bullets -> Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEach { Marked("•", it, style, color) }
        }
        is QuizBlock.Formula -> FormulaBox(modifier) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { block.lines.forEach { FormulaLine(it) } }
        }
        is QuizBlock.Values -> FormulaBox(modifier) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                block.items.forEach { FormulaLine(it) }
            }
        }
        is QuizBlock.Step -> Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            block.number?.let {
                Box(Modifier.defaultMinSize(22.dp, 22.dp).background(AppColors.Accent, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text("$it", color = AppColors.OnAccent, fontSize = 12.sp, lineHeight = 14.sp)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                block.title?.let { title ->
                    // 小标题里带算式（权重 w=d/Σd）时，等号两边留空
                    val shown = remember(title) {
                        if (title.any { it in "=≈" }) subscripts(title).replace(Regex("\\s*([=≈])\\s*"), " $1 ") else marked(title)
                    }
                    Text(shown, color = color, style = style, fontWeight = FontWeight.SemiBold)
                }
                block.body.forEach { QuizBlockView(it, Modifier, style, color) }
            }
        }
        is QuizBlock.Conclusion -> Column(modifier.fillMaxWidth()
            .background(AppColors.AccentInk.copy(alpha = .08f), RoundedCornerShape(10.dp)).padding(12.dp, 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(block.label, color = AppColors.AccentInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(marked(block.text), color = color, style = style)
        }
    }
}

@Composable
private fun Marked(mark: String, text: String, style: TextStyle, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(mark, color = AppColors.TextSecondary, style = style)
        Text(marked(text), Modifier.weight(1f), color = color, style = style)
    }
}

@Composable
private fun FormulaBox(modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().background(AppColors.ChipIdle, RoundedCornerShape(10.dp)).padding(12.dp, 9.dp)) { content() }
}

@Composable
private fun FormulaLine(text: String) {
    val (formula, note) = remember(text) { mathNote(text) }
    val chunks = remember(formula) { mathChunks(mathNodes(formula.trimEnd('：', ':'))) }
    // 读屏按原式念，不逐块念分子分母
    Column(Modifier.clearAndSetSemantics { contentDescription = text }) {
        FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            chunks.forEach { chunk ->
                Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                    chunk.forEach { MathPiece(it) }
                }
            }
        }
        note?.let { Text(it, color = AppColors.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp) }
    }
}

@Composable
private fun MathPiece(node: MathNode) {
    when (node) {
        is MathNode.Plain -> Text(node.text, fontSize = 15.sp, lineHeight = 20.sp)
        is MathNode.Power -> Text(node.text, Modifier.padding(bottom = 10.dp), fontSize = 10.sp, lineHeight = 12.sp)
        is MathNode.Fraction -> Column(Modifier.padding(horizontal = 3.dp).width(IntrinsicSize.Max),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) { node.top.forEach { MathPiece(it) } }
            HorizontalDivider(Modifier.fillMaxWidth().padding(vertical = 1.dp), 1.dp, AppColors.TextPrimary)
            Row(Modifier.padding(horizontal = 3.dp), verticalAlignment = Alignment.CenterVertically) { node.bottom.forEach { MathPiece(it) } }
        }
    }
}

@Composable
private fun QuizTable(table: QuizBlock.Table, modifier: Modifier) {
    val scale = LocalDensity.current.fontScale
    val rows = listOf(table.header) + table.rows
    // 汉字按整格、数字按大半格估列宽
    val widths = remember(table, scale) {
        table.header.indices.map { column ->
            val units = rows.maxOf { row -> row[column].sumOf { if (it.code > 0x2E80) 14.0 else 8.5 } }
            (units * scale + 18).coerceIn(44.0, if (column == 0) 116.0 * scale else 150.0 * scale).dp
        }
    }
    val shape = RoundedCornerShape(10.dp)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val total = widths.fold(0.dp) { sum, width -> sum + width }
        val stretch = if (total < maxWidth) maxWidth / total else 1f
        Column(Modifier.clip(shape).border(1.dp, AppColors.Divider, shape)
            .then(if (total > maxWidth) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) {
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(Modifier.width(total * stretch), color = AppColors.Divider)
                Row(Modifier.background(if (index == 0) AppColors.ChipIdle else Color.Transparent)
                    .semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                    row.forEachIndexed { column, cell ->
                        Text(cell, Modifier.width(widths[column] * stretch).padding(5.dp, 8.dp), textAlign = TextAlign.Center,
                            fontSize = 14.sp, lineHeight = 18.sp,
                            color = if (index == 0 || column == 0) AppColors.TextSecondary else AppColors.TextPrimary)
                    }
                }
            }
        }
    }
}
