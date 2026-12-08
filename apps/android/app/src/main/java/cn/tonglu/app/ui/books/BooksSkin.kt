package cn.tonglu.app.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppTheme

internal data class BooksPalette(
    val dark: Boolean,
    val ground: Color,
    val ink: Color,
    val secondary: Color,
    val dim: Color,
    val chip: Color,
    val line: Color,
    val slip: Color,
    val moss: Color,
    val mossSurface: Color,
) {
    val pill: Color get() = if (dark) moss else ink
    val pillInk: Color get() = ground
}

private val NocturnePine = BooksPalette(
    dark = true,
    ground = Color(0xFF0D120F),
    ink = Color(0xFFF0F3EF),
    secondary = Color(0xFFA5B2AA),
    dim = Color(0xFF86958C),
    chip = Color(0xFF1E2822),
    line = Color(0xFF222D26),
    slip = Color(0xFF151D18),
    moss = Color(0xFF6EE2A8),
    mossSurface = Color(0xFF193026),
)
private val DaylightGallery = BooksPalette(
    dark = false,
    ground = Color(0xFFF5F6F2),
    ink = Color(0xFF121815),
    secondary = Color(0xFF46524B),
    dim = Color(0xFF59655E),
    chip = Color(0xFFE6EBE5),
    line = Color(0xFFDCE2DC),
    slip = Color(0xFFFFFFFF),
    moss = Color(0xFF1E6346),
    mossSurface = Color(0xFFE1EFE8),
)

internal val BooksColors: BooksPalette
    @Composable get() = if (AppTheme.darkState) NocturnePine else DaylightGallery

private fun bookType(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = weight, fontSize = size.sp, lineHeight = lineHeight.sp)

private val BookTypography = Typography(
    headlineLarge = bookType(32, 38, FontWeight.Bold),
    headlineMedium = bookType(31, 37),
    headlineSmall = bookType(25, 31, FontWeight.Light),
    titleLarge = bookType(20, 26, FontWeight.Medium),
    titleMedium = bookType(16, 21, FontWeight.Medium),
    titleSmall = bookType(15, 20, FontWeight.SemiBold),
    bodyLarge = bookType(16, 23),
    bodyMedium = bookType(15, 22),
    bodySmall = bookType(13, 18),
    labelLarge = bookType(14, 19, FontWeight.Medium),
    labelMedium = bookType(13, 18, FontWeight.Medium),
    labelSmall = bookType(12, 16),
)

@Composable
internal fun BooksSkin(content: @Composable () -> Unit) {
    val palette = BooksColors
    val scheme = remember(palette) {
        val base = if (palette.dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = palette.moss, onPrimary = if (palette.dark) palette.ground else palette.slip,
            primaryContainer = palette.mossSurface, onPrimaryContainer = palette.moss,
            secondary = palette.ink, onSecondary = palette.ground,
            secondaryContainer = palette.chip, onSecondaryContainer = palette.ink,
            background = palette.ground, onBackground = palette.ink,
            surface = palette.slip, onSurface = palette.ink,
            surfaceContainer = palette.slip, surfaceContainerHigh = palette.slip,
            surfaceVariant = palette.chip, onSurfaceVariant = palette.ink,
            outline = palette.secondary, outlineVariant = palette.line,
            surfaceTint = Color.Transparent,
            error = palette.ink, onError = palette.ground,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = BookTypography) {
        CompositionLocalProvider(LocalContentColor provides palette.ink) {
            ProvideTextStyle(BookTypography.bodyMedium, content)
        }
    }
}

@Composable
internal fun BookChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    enabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val palette = BooksColors
    val action = if (selected == null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    else Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
    Box(
        modifier.heightIn(min = 48.dp).clip(CircleShape).then(action),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 34.dp).background(if (selected == true) palette.ink else palette.chip, CircleShape)
                .padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val ink = if (selected == true) palette.ground else palette.ink
            CompositionLocalProvider(LocalContentColor provides if (enabled) ink else ink.copy(alpha = .70f)) {
                leading?.invoke()
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                trailing?.invoke()
            }
        }
    }
}

@Composable
internal fun BookStatement(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.headlineLarge)
}

@Composable
internal fun BookSectionLabel(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier, style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun BookFigureTrio(figures: List<Pair<String, String>>) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        figures.forEachIndexed { index, (figure, label) ->
            if (index > 0) Spacer(Modifier.width(1.dp).height(52.dp).background(BooksColors.line))
            Column(Modifier.weight(1f).padding(start = if (index == 0) 0.dp else 12.dp, end = 4.dp)) {
                Text(figure, style = bookType(if (figure.length > 4) 28 else 40, 45, FontWeight.Light)
                    .copy(fontFeatureSettings = "tnum"))
                Text(label, color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun BookSlip(
    tearWidth: Dp,
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = BooksColors
    val shape = remember(tearWidth, radius) {
        object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
                val x = if (layoutDirection == LayoutDirection.Ltr) size.width - tearWidth.toPx()
                else tearWidth.toPx()
                val bite = 8.dp.toPx()
                val body = Path().apply {
                    addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height), CornerRadius(radius.toPx())))
                }
                val notches = Path().apply {
                    addOval(Rect(x - bite, -bite, x + bite, bite))
                    addOval(Rect(x - bite, size.height - bite, x + bite, size.height + bite))
                }
                Outline.Generic(Path.combine(PathOperation.Difference, body, notches))
            }
        }
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 96.dp)
            .clip(shape).background(palette.slip)
            .border(1.dp, palette.moss.copy(alpha = .30f), shape)
            .drawBehind {
                val tear = tearWidth.toPx()
                val x = if (layoutDirection == LayoutDirection.Ltr) size.width - tear else 0f
                drawRect(palette.mossSurface, Offset(x, 0f), Size(tear, size.height))
            }
            .drawWithContent {
                drawContent()
                val x = if (layoutDirection == LayoutDirection.Ltr) size.width - tearWidth.toPx()
                else tearWidth.toPx()
                drawLine(palette.moss.copy(alpha = .42f), Offset(x, 8.dp.toPx()), Offset(x, size.height - 8.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 4.dp.toPx())))
            },
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
