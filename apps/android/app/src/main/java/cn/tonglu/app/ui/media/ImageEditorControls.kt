package cn.tonglu.app.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.net.Uri
import android.util.TypedValue
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.ThemeSystemBars
import ja.burhanrashid52.photoeditor.TextStyleBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun ImageMediaDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false,
    )) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.apply {
                setWindowAnimations(0)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
        }
        content()
    }
}

internal enum class EditInk(val label: String, val color: Color) {
    White("白色", Color.White), Black("黑色", Color.Black), Red("红色", Color(0xFFF64D54)),
    Yellow("黄色", Color(0xFFFFD24C)), Green("绿色", Color(0xFF43D17D)), Blue("蓝色", Color(0xFF4D90FE)),
}

@Composable
internal fun EditorSurface(content: @Composable ColumnScope.() -> Unit) {
    ThemeSystemBars(dark = true)
    Surface(Modifier.fillMaxSize(), color = Color.Black, contentColor = Color.White) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), content = content)
    }
}

internal fun editorAccentInk(): Color = lerp(AppColors.Accent, Color.White, .5f)

@Composable
internal fun EditorAction(label: String, enabled: Boolean, selected: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = if (selected) editorAccentInk() else Color.White,
            disabledContentColor = Color.White.copy(alpha = .38f))) { Text(label) }
}

@Composable
internal fun EditorInkOptions(selected: EditInk, enabled: Boolean = true, onSelect: (EditInk) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        EditInk.entries.forEach { ink ->
            IconButton(onClick = { onSelect(ink) }, enabled = enabled,
                modifier = Modifier.semantics { contentDescription = ink.label }) {
                Surface(Modifier.size(24.dp), shape = CircleShape, color = ink.color,
                    border = BorderStroke(if (selected == ink) 3.dp else 1.dp, if (selected == ink) editorAccentInk() else Color.Gray)) {}
            }
        }
    }
}

@Composable
internal fun EditorTextInput(
    input: String,
    onInput: (String) -> Unit,
    ink: EditInk,
    onInk: (EditInk) -> Unit,
    background: Boolean,
    onToggleBackground: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        TextField(input, onInput, Modifier.fillMaxWidth().focusRequester(focus), maxLines = 3,
            placeholder = { Text("输入图片文字") },
            colors = TextFieldDefaults.colors(focusedContainerColor = AppColors.SurfaceOpaque,
                unfocusedContainerColor = AppColors.SurfaceOpaque, focusedTextColor = AppColors.TextPrimary,
                unfocusedTextColor = AppColors.TextPrimary, focusedPlaceholderColor = AppColors.TextSecondary,
                unfocusedPlaceholderColor = AppColors.TextSecondary))
        EditorInkOptions(ink, onSelect = onInk)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            EditorAction(if (background) "背景开" else "背景关", true, background, onToggleBackground)
            Spacer(Modifier.weight(1f))
            EditorAction("取消", true, onClick = onCancel)
            EditorAction("添加文字", input.isNotBlank(), selected = true, onClick = onConfirm)
        }
    }
}

internal fun makeLabelBitmap(
    context: Context, text: String, ink: Color, hasBackground: Boolean, document: ImageEditDocument,
): Bitmap {
    val textSize = (minOf(document.width, document.height) * .075f).coerceAtLeast(1f)
    val padding = (textSize * .25f).roundToInt().coerceAtLeast(1)
    val label = TextView(context).apply {
        this.text = text
        TextStyleBuilder().apply {
            withTextColor(ink.toArgb())
            withTextFont(Typeface.DEFAULT_BOLD)
            if (hasBackground) withBackgroundColor(if (ink.luminance() < .18f) {
                Color.White.copy(alpha = .9f).toArgb()
            } else Color.Black.copy(alpha = .8f).toArgb())
        }.applyStyle(this)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize)
        setPadding(padding, padding, padding, padding)
        measure(View.MeasureSpec.makeMeasureSpec(document.width, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(document.height, View.MeasureSpec.AT_MOST))
        layout(0, 0, measuredWidth, measuredHeight)
    }
    return Bitmap.createBitmap(label.width, label.height, Bitmap.Config.ARGB_8888).also { label.draw(Canvas(it)) }
}

internal suspend fun isGif(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    context.contentResolver.openInputStream(uri)?.buffered()?.use {
        it.read() == 'G'.code && it.read() == 'I'.code && it.read() == 'F'.code
    } == true
}
