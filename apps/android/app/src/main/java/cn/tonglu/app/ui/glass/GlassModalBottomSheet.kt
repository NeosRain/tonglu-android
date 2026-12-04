package cn.tonglu.app.ui.glass

import android.os.Build
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import cn.tonglu.app.ui.AppTheme
import cn.tonglu.app.ui.dialogWindow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassModalBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    containerColor: Color,
    contentColor: Color = contentColorFor(containerColor),
    content: @Composable ColumnScope.() -> Unit,
) {
    val blur = rememberWindowScrimBlur()
    val scrimColor = if (blur) Color.Black.copy(alpha = scrimDimAmount(true, AppTheme.darkState, 0f))
        else BottomSheetDefaults.ScrimColor
    var heights by remember { mutableStateOf(IntSize.Zero) }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = if (blur) Modifier.onGloballyPositioned {
            heights = IntSize(it.size.height, it.findRootCoordinates().size.height)
        } else Modifier,
        containerColor = containerColor,
        contentColor = contentColor,
        scrimColor = scrimColor,
    ) {
        if (blur && Build.VERSION.SDK_INT >= 31) {
            val window = checkNotNull(LocalView.current.dialogWindow())
            WindowBackdropBlur(window) {
                val (sheetHeight, windowHeight) = heights
                if (sheetHeight == 0 || !sheetState.hasExpandedState) 0f else {
                    val visibleHeight = if (sheetState.hasPartiallyExpandedState) windowHeight * .5f
                        else minOf(sheetHeight, windowHeight).toFloat()
                    ((windowHeight - sheetState.requireOffset()) / visibleHeight).coerceIn(0f, 1f)
                }
            }
        }
        content()
    }
}
