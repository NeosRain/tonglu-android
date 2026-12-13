package cn.tonglu.app.ui.books

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.books.BookListing

internal fun BookListing.poster(): BookPoster = bookPoster(
    book?.isbn, book?.title ?: "已移除", book?.edition, condition?.let { bookConditionLabel(it.name) },
)

@Composable
internal fun BookPosterCover(
    poster: BookPoster,
    modifier: Modifier = Modifier,
    fullBleed: Boolean = false,
    topPadding: Dp = 0.dp,
) {
    val colors = poster.palette
    val paper = Color(colors.paper)
    val ink = Color(colors.ink)
    val band = Color(colors.subBg)
    val bandInk = Color(colors.subInk)
    val shape = RoundedCornerShape(if (fullBleed) 0.dp else BookSize.coverCorner)
    BoxWithConstraints(
        modifier.aspectRatio(4f / 5f)
            .clip(shape).background(paper).border(1.dp, ink.copy(alpha = .14f), shape)
            .clearAndSetSemantics {},
    ) {
        val coverWidth = maxWidth
        val thumbnail = coverWidth < 72.dp
        val obi = !thumbnail && poster.layout == BookPosterLayout.OBI_ISSUE
        val mainWidth = coverWidth * if (obi) .79f else 1f
        val height = coverWidth * 1.25f
        val start = coverWidth * .10f
        val rule = when (poster.layout) {
            BookPosterLayout.MARBER_BAND -> .14f
            BookPosterLayout.SWISS_ASYM -> .22f
            BookPosterLayout.OBI_ISSUE -> .12f
        }
        val ruleTop = maxOf(topPadding + height * .10f, height * rule)
        val titleTop = if (thumbnail) height * .10f else ruleTop + height * .03f
        val widthSp = with(LocalDensity.current) { mainWidth.toSp() }
        val titleSize = widthSp * when (poster.shortTitle.codePointCount(0, poster.shortTitle.length)) {
            2 -> .30f
            3 -> .23f
            else -> .18f
        }
        val meta = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            fontSize = widthSp * .058f, lineHeight = widthSp * .073f)

        PosterMotif(poster.motif, Color(colors.accent), Modifier.matchParentSize(), if (obi) .79f else 1f)
        if (obi) {
            Column(
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(coverWidth * .21f)
                    .background(band).padding(top = topPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                poster.caption.codePoints().limit(14).toArray().forEach { glyph ->
                    Text(String(intArrayOf(glyph), 0, 1), color = bandInk, style = meta)
                }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val spine = size.width * .065f
            drawLine(Color.Black.copy(alpha = .16f), Offset(spine, 0f), Offset(spine, size.height), 1.dp.toPx())
            val edge = spine + 1.dp.toPx()
            drawLine(Color.White.copy(alpha = .14f), Offset(edge, 0f), Offset(edge, size.height), 1.dp.toPx())
            if (!thumbnail && !obi) {
                val y = ruleTop.toPx()
                drawLine(ink.copy(alpha = if (poster.layout == BookPosterLayout.MARBER_BAND) .85f else .45f),
                    Offset(spine, y), Offset(size.width, y), 1.dp.toPx())
            }
        }
        if (!thumbnail) {
            Row(Modifier.width(mainWidth).padding(start = start, end = coverWidth * .06f, top = topPadding + height * .045f),
                horizontalArrangement = Arrangement.SpaceBetween) {
                if (poster.layout == BookPosterLayout.MARBER_BAND) Text("TAIMI", color = ink, style = meta, maxLines = 1)
                Text(poster.codeTag, color = ink, style = meta, maxLines = 1)
            }
        }
        Column(Modifier.width(mainWidth).padding(start = start, end = coverWidth * .025f, top = titleTop)) {
            Text(poster.shortTitle, color = ink, maxLines = 1,
                style = TextStyle(fontWeight = FontWeight.Black, fontSize = titleSize,
                    lineHeight = titleSize * 1.14f, letterSpacing = titleSize * -.04f))
            if (!thumbnail) {
                Text(poster.subTag, Modifier.background(band, RoundedCornerShape(2.dp))
                    .padding(horizontal = coverWidth * .025f, vertical = 1.dp),
                    color = bandInk, style = meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!thumbnail && !obi && poster.caption.isNotEmpty()) {
            Text(poster.caption,
                Modifier.align(Alignment.BottomStart).padding(start = start, end = 6.dp, bottom = height * .04f)
                    .background(paper, RoundedCornerShape(2.dp)).padding(horizontal = 2.dp),
                color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, style = meta)
        }
    }
}

@Composable
private fun PosterMotif(motif: BookPosterMotif, ink: Color, modifier: Modifier, widthFraction: Float) {
    Canvas(modifier) {
        val width = size.width * widthFraction
        val top = size.height * .46f
        val bottom = size.height * .95f
        val unit = width * .64f
        val left = width - unit * .98f
        val center = Offset(left + unit / 2, (top + bottom) / 2)
        val stroke = unit * .024f
        clipRect(top = top, right = width, bottom = bottom) {
            when (motif) {
                BookPosterMotif.STRIPED_DISC -> {
                    val disc = Path().apply { addOval(Rect(left, top, left + unit, top + unit)) }
                    clipPath(disc) {
                        repeat(8) { row ->
                            drawRect(ink, Offset(left, top + row * unit / 8), Size(unit, unit / 13))
                        }
                    }
                    drawCircle(ink.copy(alpha = .8f), unit * .20f, Offset(left, top + unit * .63f), style = Stroke(stroke))
                }
                BookPosterMotif.BAUHAUS_BLOCKS -> {
                    val block = unit / 4
                    repeat(3) { row ->
                        repeat(2) { col ->
                            drawRect(ink, Offset(left + (col * 2 + (row + 1) % 2) * block, top + row * block),
                                Size(block, block))
                        }
                    }
                    drawLine(ink.copy(alpha = .55f), Offset(width * .15f, top + stroke), Offset(width, top + stroke), stroke / 2)
                }
                BookPosterMotif.CONCENTRIC_TARGET -> {
                    repeat(4) { ring ->
                        drawCircle(ink, unit * (.13f + ring * .105f), center, style = Stroke(stroke))
                    }
                    drawCircle(ink, unit * .052f, center)
                }
                BookPosterMotif.HALFTONE_MATRIX -> {
                    val gap = unit / 6.8f
                    repeat(6) { row ->
                        repeat(6) { col ->
                            drawCircle(ink, gap * (.39f - (row + col) * .029f),
                                Offset(left + (col + .6f) * gap, top + (row + .7f) * gap))
                        }
                    }
                }
                BookPosterMotif.CONSTRUCT_WAVES -> repeat(4) { row ->
                    val y = top + unit * (.18f + row * .16f)
                    val wave = Path().apply {
                        moveTo(left, y)
                        cubicTo(left + unit * .18f, y - unit * .22f, left + unit * .34f, y - unit * .22f, left + unit * .50f, y)
                        cubicTo(left + unit * .64f, y + unit * .23f, left + unit * .80f, y + unit * .23f, left + unit * .90f, y)
                    }
                    drawPath(wave, ink, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                BookPosterMotif.ARCHITECT_ARC -> {
                    val cross = Offset(left + unit * .12f, top + unit * .19f)
                    val arm = unit * .16f
                    drawArc(ink, 180f, 90f, useCenter = true,
                        topLeft = Offset(width - unit * 1.28f, bottom - unit * 1.28f), size = Size(unit * 2.56f, unit * 2.56f))
                    drawCircle(ink.copy(alpha = .42f), arm, cross)
                    drawLine(ink, cross - Offset(arm, 0f), cross + Offset(arm, 0f), stroke / 2)
                    drawLine(ink, cross - Offset(0f, arm), cross + Offset(0f, arm), stroke / 2)
                }
            }
        }
    }
}
