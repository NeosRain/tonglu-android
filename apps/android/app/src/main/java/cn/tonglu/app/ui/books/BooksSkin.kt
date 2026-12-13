package cn.tonglu.app.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.glass.appSurface

internal object BookSize {
    val bar = 50.dp
    val corner = AppSurfaceCorner
    val coverCorner = 5.dp
    val publishClearance = 88.dp
    val wideInset = 24.dp
    val inset = 16.dp
    val gap = 12.dp
    val small = 8.dp
    val tight = 4.dp
    val tagInset = 2.dp
}

internal data class BooksPalette(
    val dark: Boolean,
    val ground: Color,
    val ink: Color,
    val secondary: Color,
    val dim: Color,
    val chip: Color,
    val line: Color,
    val slip: Color,
    val accent: Color,
    val accentSurface: Color,
    val pill: Color,
    val pillInk: Color,
    val price: Color,
)

internal val BooksColors: BooksPalette
    @Composable get() = BooksPalette(
        dark = AppTheme.darkState,
        ground = AppColors.CanvasOpaque,
        ink = AppColors.TextPrimary,
        secondary = AppColors.TextSecondary,
        dim = AppColors.TextMuted,
        chip = AppColors.ChipIdle,
        line = AppColors.Divider,
        slip = AppColors.SurfaceOpaque,
        accent = AppColors.AccentInk,
        accentSurface = AppColors.Accent.copy(alpha = .12f).compositeOver(AppColors.SurfaceOpaque),
        pill = AppColors.Accent,
        pillInk = AppColors.OnAccent,
        price = if (AppTheme.darkState) Color(0xFF22D3EE) else AppColors.AccentInk,
    )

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
            primary = palette.pill, onPrimary = palette.pillInk,
            primaryContainer = palette.accentSurface, onPrimaryContainer = palette.accent,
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
            Modifier.heightIn(min = 34.dp).background(if (selected == true) palette.pill else palette.chip, CircleShape)
                .padding(horizontal = BookSize.gap, vertical = BookSize.tight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BookSize.tight),
        ) {
            val ink = if (selected == true) palette.pillInk else palette.ink
            CompositionLocalProvider(LocalContentColor provides if (enabled) ink else ink.copy(alpha = .70f)) {
                leading?.invoke()
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                trailing?.invoke()
            }
        }
    }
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
            Column(Modifier.weight(1f).padding(start = if (index == 0) 0.dp else BookSize.gap, end = BookSize.tight)) {
                Text(figure, style = bookType(if (figure.length > 4) 18 else 24, 30, FontWeight.SemiBold)
                    .copy(fontFeatureSettings = "tnum"))
                Text(label, color = BooksColors.secondary, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun BookSlip(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier.fillMaxWidth().appSurface().heightIn(min = 96.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
