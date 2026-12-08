package cn.tonglu.app.ui.books

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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

internal class BookPosterInks(
    val top: Color,
    val bottom: Color,
    val title: Color,
    val motif: Color,
    val lend: Color,
    val deep: Color,
    val floor: Color,
    val middle: Color? = null,
) {
    fun paper(): Brush = if (middle == null) Brush.verticalGradient(listOf(top, bottom))
    else Brush.verticalGradient(0f to top, .55f to middle, 1f to bottom)
}

private val posterInks = mapOf(
    BookPosterFamily.AMBER to BookPosterInks(
        Color(0xFFF8B828), Color(0xFFD9301A), Color(0xFF120902), Color(0xFFFFE98A),
        Color(0xFFFFA63A), Color(0xFF2A1404), Color(0xFF120902), middle = Color(0xFFF07A1E),
    ),
    BookPosterFamily.COBALT to BookPosterInks(
        Color(0xFF10100F), Color(0xFF10100F), Color(0xFFF1E9CF), Color(0xFF2B63F0),
        Color(0xFF5B8CFF), Color(0xFF06122E), Color(0xFF030814),
    ),
    BookPosterFamily.RED to BookPosterInks(
        Color(0xFF0B0706), Color(0xFF0B0706), Color(0xFFF0281E), Color(0xFFF0281E),
        Color(0xFFFF4438), Color(0xFF2A0806), Color(0xFF120403),
    ),
    BookPosterFamily.PINK to BookPosterInks(
        Color(0xFFF6C3CF), Color(0xFFEFA9BC), Color(0xFF8F1230), Color(0xFF1E8A4A),
        Color(0xFFFF9DB6), Color(0xFF2B0B16), Color(0xFF12050A),
    ),
    BookPosterFamily.EMERALD to BookPosterInks(
        Color(0xFF19AE78), Color(0xFF0F9466), Color(0xFF020E0A), Color(0xFFF1E9CF),
        Color(0xFF4FE0A6), Color(0xFF03241A), Color(0xFF020E0A),
    ),
    BookPosterFamily.YELLOW to BookPosterInks(
        Color(0xFFF2D22E), Color(0xFFF2D22E), Color(0xFF111111), Color(0xFF111111),
        Color(0xFFF2D22E), Color(0xFF262003), Color(0xFF100D02),
    ),
    BookPosterFamily.VIOLET to BookPosterInks(
        Color(0xFFB9A7F5), Color(0xFFB9A7F5), Color(0xFF1A1440), Color(0xFFFF5A1F),
        Color(0xFFB9A7F5), Color(0xFF15102E), Color(0xFF090714),
    ),
    BookPosterFamily.CREAM to BookPosterInks(
        Color(0xFFEFE6C8), Color(0xFFEFE6C8), Color(0xFF1F4FD8), Color(0xFF1F4FD8),
        Color(0xFF7FB2FF), Color(0xFF0A1730), Color(0xFF040A16),
    ),
    BookPosterFamily.ORANGE to BookPosterInks(
        Color(0xFFFF6A1A), Color(0xFFFF6A1A), Color(0xFF111111), Color(0xFF111111),
        Color(0xFFFF7A2E), Color(0xFF2A1004), Color(0xFF120702),
    ),
    BookPosterFamily.BLACK to BookPosterInks(
        Color(0xFF0D0D0D), Color(0xFF0D0D0D), Color(0xFFF1E9CF), Color(0xFFF1E9CF),
        Color(0xFFF1E9CF), Color(0xFF1C1A14), Color(0xFF0C0B08),
    ),
)

internal val BookPoster.inks: BookPosterInks get() = posterInks.getValue(family)

internal fun BookListing.poster(): BookPoster = bookPoster(book?.isbn, book?.title ?: "已移除")

internal fun BookListing.posterCaption(): String =
    listOfNotNull(book?.edition?.takeIf(String::isNotBlank), condition?.label).joinToString(" · ")

@Composable
internal fun BookPosterCover(
    poster: BookPoster,
    caption: String,
    modifier: Modifier = Modifier,
    fullBleed: Boolean = false,
    topPadding: Dp = 0.dp,
) {
    val inks = poster.inks
    val paper = remember(inks) { inks.paper() }
    BoxWithConstraints(
        modifier.aspectRatio(4f / 5f)
            .clip(RoundedCornerShape(if (fullBleed) 0.dp else 4.dp)).background(paper)
            .clearAndSetSemantics {},
    ) {
        val artWidth = maxWidth.coerceAtMost(560.dp)
        val widthSp = with(LocalDensity.current) { artWidth.toSp() }
        val letteringWidth = if (fullBleed) .78f else .86f
        val titleSize = widthSp * (letteringWidth / poster.shortTitle.codePointCount(0, poster.shortTitle.length).coerceAtLeast(2))
        val titleTop = if (fullBleed) topPadding + 58.dp else maxWidth * .075f
        val captionInk = if (poster.family == BookPosterFamily.AMBER) Color.Black else inks.title
        if (poster.motif == BookPosterMotif.NUMBER) {
            Text(
                poster.number.toString(),
                Modifier.align(Alignment.BottomEnd).padding(end = artWidth * .02f, bottom = artWidth * .10f),
                color = inks.motif.copy(alpha = .7f),
                style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
                    fontSize = widthSp * .60f, lineHeight = widthSp * .65f),
            )
        } else {
            PosterMotif(poster.motif, inks.motif, Modifier.matchParentSize(), if (fullBleed) .50f else .41f)
        }
        Text(
            poster.shortTitle, Modifier.padding(start = artWidth * .065f, top = titleTop),
            color = inks.title, maxLines = 1,
            style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
                fontSize = titleSize, lineHeight = titleSize, letterSpacing = titleSize * -.035f),
        )
        if (caption.isNotBlank()) {
            val titleDp = artWidth * (letteringWidth / poster.shortTitle.codePointCount(0, poster.shortTitle.length).coerceAtLeast(2))
            val position = if (fullBleed) Modifier.padding(top = titleTop + titleDp * 1.35f)
            else Modifier.align(Alignment.BottomStart)
                .padding(bottom = artWidth * if (poster.family == BookPosterFamily.AMBER) .11f else .055f)
            Text(
                caption, position.padding(horizontal = artWidth * .065f),
                color = captionInk, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
                    fontSize = widthSp * if (fullBleed) .043f else .056f),
            )
        }
    }
}

@Composable
private fun PosterMotif(motif: BookPosterMotif, ink: Color, modifier: Modifier, topFraction: Float) {
    Canvas(modifier) {
        val width = size.width
        val unit = width * .60f
        val left = width * .48f
        val top = size.height * topFraction
        val center = Offset(left + unit / 2, top + unit / 2)
        clipRect(left = left, top = top, bottom = size.height * .89f) {
            when (motif) {
                BookPosterMotif.STRIPED_DISC -> {
                    val disc = Path().apply { addOval(Rect(left, top, left + unit, top + unit)) }
                    clipPath(disc) {
                        repeat(8) { row ->
                            drawRect(ink, Offset(left, top + row * unit / 8), Size(unit, unit / 17))
                        }
                    }
                }
                BookPosterMotif.RINGS -> repeat(6) { ring ->
                    drawCircle(ink, radius = unit * (.10f + ring * .072f), center = center, style = Stroke(unit / 85))
                }
                BookPosterMotif.CHECKERBOARD -> {
                    val square = unit / 5
                    repeat(5) { row ->
                        repeat(5) { col ->
                            if ((row + col) % 2 == 0) drawRect(ink, Offset(left + col * square, top + row * square), Size(square, square))
                        }
                    }
                }
                BookPosterMotif.DOTS -> {
                    val gap = unit / 7
                    repeat(7) { row ->
                        repeat(7) { col ->
                            drawCircle(ink, radius = gap * (.32f - (col + row) * .016f),
                                center = Offset(left + (col + .5f) * gap, top + (row + .5f) * gap))
                        }
                    }
                }
                BookPosterMotif.WAVES -> repeat(6) { row ->
                    val y = top + (row + 1) * unit / 9
                    val wave = Path().apply {
                        moveTo(left, y)
                        cubicTo(left + unit * .25f, y - unit * .25f, left + unit * .50f, y + unit * .25f, left + unit * .75f, y)
                        quadraticTo(left + unit * .91f, y - unit * .15f, left + unit, y)
                    }
                    drawPath(wave, ink, style = Stroke(unit / 72))
                }
                BookPosterMotif.NUMBER -> Unit
            }
        }
    }
}
