package cn.tonglu.app.ui.books

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.R
import cn.tonglu.app.data.books.BookListing
import cn.tonglu.app.data.books.BuybackSession
import kotlinx.coroutines.delay

private val heroInk = Color(0xFFFAF8F2)
private val heroButtonInk = Color(0xFF102119)

private enum class BookHero(val start: Color, val end: Color, val accent: Color) {
    COURSES(Color(0xFF1D4231), Color(0xFF0D1913), Color(0xFFB9F4D5)),
    BUYBACK(Color(0xFFA32218), Color(0xFF6E120C), Color(0xFFFFE5B4)),
    OFFICIAL(Color(0xFF1639AD), Color(0xFF0B1B56), Color(0xFFDCE8FF)),
}

@Composable
internal fun BookHeroPager(
    courses: List<BookListing>,
    courseCount: String,
    session: BuybackSession?,
    official: List<BookListing>,
    onCourses: () -> Unit,
    onBuyback: (() -> Unit)?,
    onOfficial: () -> Unit,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    val slides = buildList {
        if (courses.isNotEmpty()) add(BookHero.COURSES)
        if (session != null && onBuyback != null) add(BookHero.BUYBACK)
        if (official.isNotEmpty()) add(BookHero.OFFICIAL)
    }
    if (slides.isEmpty()) return

    key(slides) {
        val pager = rememberPagerState { slides.size }
        val dragging by pager.interactionSource.collectIsDraggedAsState()
        LaunchedEffect(dragging) {
            if (!dragging && slides.size > 1) {
                while (true) {
                    delay(5_000)
                    if (!pager.isScrollInProgress) pager.animateScrollToPage((pager.settledPage + 1) % slides.size)
                }
            }
        }
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        HorizontalPager(
            state = pager,
            modifier = modifier.fillMaxWidth().height((if (wide) 276.dp else 306.dp) * fontScale)
                .clip(RoundedCornerShape(BookSize.corner)),
        ) { page ->
            val hero = slides[page]
            when (hero) {
                BookHero.COURSES -> BookHeroSlide(
                    hero, wide, page, slides.size,
                    stringResource(R.string.book_hero_courses_label),
                    stringResource(R.string.book_hero_courses_title),
                    stringResource(R.string.book_hero_courses_summary),
                    stringResource(R.string.book_hero_courses_action, courseCount),
                    onCourses,
                ) { width -> BookHeroFan(courses, width, wide) }
                BookHero.BUYBACK -> {
                    val slot = checkNotNull(session)
                    BookHeroSlide(
                        hero, wide, page, slides.size,
                        stringResource(R.string.book_hero_buyback_label),
                        stringResource(R.string.book_hero_buyback_title),
                        bookSessionTime(slot.startsAt, slot.endsAt) + "\n" + slot.place,
                        stringResource(R.string.book_hero_buyback_action),
                        checkNotNull(onBuyback),
                    ) { width -> BookHeroTicket(width) }
                }
                BookHero.OFFICIAL -> BookHeroSlide(
                    hero, wide, page, slides.size,
                    stringResource(R.string.book_official),
                    stringResource(R.string.book_hero_official_title),
                    stringResource(R.string.book_hero_official_summary),
                    stringResource(R.string.book_hero_official_action),
                    onOfficial,
                ) { width -> BookHeroFan(official, width, wide) }
            }
        }
    }
}

@Composable
private fun BookHeroSlide(
    hero: BookHero,
    wide: Boolean,
    page: Int,
    pageCount: Int,
    label: String,
    title: String,
    summary: String,
    action: String,
    onClick: () -> Unit,
    art: @Composable (Dp) -> Unit,
) {
    val inset = if (wide) BookSize.wideInset else BookSize.inset
    val largeText = LocalDensity.current.fontScale >= 1.4f
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(hero.start, hero.end)))) {
        Canvas(Modifier.matchParentSize()) {
            val step = 44.dp.toPx()
            val line = heroInk.copy(alpha = .08f)
            repeat((size.width / step).toInt()) { i ->
                val x = (i + 1) * step
                drawLine(line, Offset(x, 0f), Offset(x, size.height))
            }
            repeat((size.height / step).toInt()) { i ->
                val y = (i + 1) * step
                drawLine(line, Offset(0f, y), Offset(size.width, y))
            }
        }
        val copyWidth = maxWidth * when {
            largeText -> .72f
            wide -> .48f
            else -> .55f
        }
        val artWidth = maxWidth - copyWidth
        Box(Modifier.align(Alignment.CenterEnd).width(artWidth).padding(bottom = 30.dp),
            contentAlignment = Alignment.CenterEnd) {
            art(artWidth)
        }
        Column(Modifier.fillMaxSize().padding(horizontal = inset, vertical = BookSize.gap)) {
            Column(Modifier.width(copyWidth - inset).weight(1f).padding(top = 5.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, color = hero.accent, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold)
                Text(title, color = heroInk, fontWeight = FontWeight.Black,
                    fontSize = if (wide) 30.sp else 25.sp, lineHeight = if (wide) 35.sp else 29.sp)
                Text(summary, color = heroInk, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp).weight(1f, fill = false),
                    shape = CircleShape, contentPadding = PaddingValues(horizontal = 13.dp, vertical = 5.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = heroInk, contentColor = heroButtonInk)) {
                    Text(action, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                if (pageCount > 1) Row(Modifier.padding(start = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(pageCount) { index ->
                        Box(Modifier.size(width = if (index == page) 22.dp else 7.dp, height = 7.dp)
                            .background(if (index == page) heroInk else heroInk.copy(alpha = .40f), CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun BookHeroFan(rows: List<BookListing>, width: Dp, wide: Boolean) {
    val posters = remember(rows) { distinctBookPosters(rows.take(3).map(BookListing::poster)) }
    val coverWidth = (width * if (wide) .59f else .74f).coerceAtMost(if (wide) 142.dp else 124.dp)
    val fanSpread = (width - coverWidth - 12.dp).coerceAtLeast(0.dp)
    Box(Modifier.fillMaxWidth().height(coverWidth * 1.25f + 52.dp)) {
        for (index in posters.indices.reversed()) {
            val x = when (index) {
                2 -> fanSpread
                1 -> 8.dp
                else -> fanSpread * .45f + 6.dp
            }
            val y = when (index) {
                2 -> 2.dp
                1 -> 19.dp
                else -> 48.dp
            }
            val angle = when (index) {
                2 -> -11f
                1 -> 7f
                else -> -4f
            }
            BookPosterCover(posters[index], Modifier.align(Alignment.TopEnd).padding(top = y, end = x)
                .width(if (index == 0) coverWidth else coverWidth * .90f)
                .rotate(angle).shadow(9.dp, RoundedCornerShape(BookSize.coverCorner)))
        }
    }
}

@Composable
private fun BookHeroTicket(width: Dp) {
    Canvas(Modifier.width(width).height(198.dp)) {
        val w = size.width
        val h = size.height
        val center = Offset(w * .48f, h * .49f)
        val gold = Color(0xFFFFDC92)
        rotate(-13f, center) {
            drawCircle(gold.copy(alpha = .34f), w * .38f, center, style = Stroke(2.dp.toPx()))
            drawCircle(gold.copy(alpha = .24f), w * .44f, center, style = Stroke(1.dp.toPx()))
            drawRect(gold, Offset(w * .14f, h * .34f), Size(w * .70f, h * .30f))
            val tear = w * .63f
            drawLine(BookHero.BUYBACK.end, Offset(tear, h * .35f), Offset(tear, h * .63f),
                strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)))
            repeat(7) { i ->
                val x = w * (.24f + i * .047f)
                drawLine(BookHero.BUYBACK.end, Offset(x, h * .42f), Offset(x, h * .56f),
                    strokeWidth = (if (i % 3 == 0) 3.dp else 1.dp).toPx())
            }
        }
    }
}
