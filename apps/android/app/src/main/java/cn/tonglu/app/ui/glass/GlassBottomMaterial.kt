package cn.tonglu.app.ui.glass

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.shadow.Shadow
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported

/** Background-only sibling layer. It must never contain the glass that samples it. */
internal val LocalGlassBaseBackdrop = staticCompositionLocalOf<Backdrop?> { null }

internal val LocalGlassNavigationEnabled = staticCompositionLocalOf { false }

internal const val NAVIGATION_GLASS_PREF_KEY = "glass_nav_v2"

internal fun readNavigationGlassPreference(getBoolean: (String, Boolean) -> Boolean): Boolean =
    getBoolean(NAVIGATION_GLASS_PREF_KEY, true)

internal fun canUseNavigationGlass(enabled: Boolean, sdk: Int, wallpaperActive: Boolean, shaderSupported: () -> Boolean): Boolean =
    wallpaperActive && canUseLiquidTabs(enabled, sdk, shaderSupported)

// 底栏从页面视口取样，无需壁纸。页面材质和顶栏仍由壁纸控制。
internal fun canUseLiquidTabs(enabled: Boolean, sdk: Int, shaderSupported: () -> Boolean): Boolean =
    enabled && sdk >= 33 && shaderSupported()

internal fun Modifier.darkNavigationBorder(shape: Shape): Modifier =
    border(.5.dp, GlassTokens.DarkNavigationOutline, shape)

internal val DarkNavigationShadow = Shadow(radius = 20.dp, color = Color.Black, alpha = .40f)

/** 限制极亮或极暗图片的影响，保留轮廓，同时让文字直接绘制在玻璃上方。 */
internal fun BackdropEffectScope.navigationBackdropTone(dark: Boolean) {
    colorControls(
        brightness = GlassTokens.navigationBackdropBrightness(dark),
        contrast = GlassTokens.navigationBackdropContrast(dark),
    )
}

/** Transparent text layers need the actual page background underneath the blurred copy. */
@Composable
internal fun rememberBottomBackdrop(content: Backdrop): Backdrop {
    val canvas = AppColors.CanvasOpaque
    val fallback = rememberCanvasBackdrop { drawRect(canvas) }
    return rememberCombinedBackdrop(LocalGlassBaseBackdrop.current ?: fallback, content)
}

/** One material for action bars; navigation and comment capsules use the same endpoints. */
@Composable
internal fun GlassBottomActionPanel(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    style: GlassPanelStyle = GlassPanelStyle.Bottom,
    shape: Shape = RoundedCornerShape(GlassBottomTokens.CornerDp.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val supported = remember { Build.VERSION.SDK_INT >= 33 && isRuntimeShaderSupported() }
    CompositionLocalProvider(LocalContentColor provides AppColors.TextPrimary) {
        if (supported) GlassActionPanel(rememberBottomBackdrop(backdrop), modifier, style = style, shape = shape, content = content)
        else Surface(modifier, shape = shape,
            color = if (GlassTokens.DarkGlass) GlassTokens.ContainerDark else GlassTokens.ContainerLight,
            shadowElevation = 4.dp) { Column(content = content) }
    }
}
