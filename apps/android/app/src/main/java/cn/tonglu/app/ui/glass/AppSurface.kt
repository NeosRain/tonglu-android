package cn.tonglu.app.ui.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.theme.ThemeAccent
import cn.tonglu.app.ui.theme.ThemeCanvas
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

internal val AppSurfaceCorner: Dp get() = ThemeAccent.palette.cardCorner
internal val AppSurfaceShape get() = RoundedCornerShape(AppSurfaceCorner)
internal val AppSurfaceCapsule = RoundedCornerShape(50)

/**
 * 全 App 唯一的表面材质。
 *
 * - 底色沿用「卡片透光」用户档位（[ThemeCanvas.resolveCard]），深浅色各自一套；
 * - 开启玻璃、有壁纸且有 shader 能力时按 16dp 磨砂取样，否则退回同色面板；
 * - 只画一层 1px 高光描边，圆角统一 [AppSurfaceCorner] 或 [AppSurfaceCapsule]。
 *
 * 采样层只应包含壁纸，或调用方传入的内容兄弟层；玻璃容器内不再叠加第二层玻璃。
 */
@Composable
internal fun Modifier.appSurface(
    shape: Shape = AppSurfaceShape,
    backdrop: Backdrop? = LocalGlassBaseBackdrop.current,
): Modifier {
    if (!ThemeCanvas.wallpaperActive) return background(AppColors.SurfaceOpaque, shape).clip(shape)
    val dark = AppTheme.darkState
    val tint = ThemeCanvas.resolveCard(AppColors.SurfaceOpaque, dark)
    val outline = Color.White.copy(alpha = if (dark) 0.24f else 0.70f)
    val blurSupported = remember { Build.VERSION.SDK_INT >= 33 && isRuntimeShaderSupported() }
    val glassEnabled = LocalGlassNavigationEnabled.current
    val material = if (glassEnabled && blurSupported && backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = { blur(16.dp.toPx()) },
            highlight = null,
            shadow = null,
            onDrawSurface = { drawRect(tint) },
        )
    } else {
        Modifier.background(tint, shape)
    }
    return this.then(material).clip(shape).border(Dp.Hairline, outline, shape)
}

@Composable
internal fun AppSurface(
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalGlassBaseBackdrop.current,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ink = AppColors.TextPrimary
    CompositionLocalProvider(LocalContentColor provides ink, MiuixContentColor provides ink) {
        Column(
            modifier.appSurface(backdrop = backdrop)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
            content = content,
        )
    }
}
