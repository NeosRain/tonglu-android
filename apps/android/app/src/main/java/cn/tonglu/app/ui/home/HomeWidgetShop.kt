package cn.tonglu.app.ui.home

import android.content.ClipData
import android.content.ClipDescription
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.glass.AppSurfaceShape
import cn.tonglu.app.ui.LaunchSource
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

internal class HomeWidget(
    val id: HomeWidgetId,
    val preview: @Composable () -> Unit,
    val content: @Composable (LaunchSource) -> Unit,
)

internal const val HomeWidgetDragMime = "application/vnd.cn.tonglu.home-widget"

internal data class HomeWidgetTransfer(val session: Any, val id: HomeWidgetId)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeWidgetShopHost(
    open: Boolean,
    dragging: Boolean,
    widgets: List<HomeWidget>,
    layout: HomeWidgetLayout,
    session: Any,
    onAdd: (HomeWidgetId) -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.Hidden,
        skipHiddenState = false,
    )
    val modal = open && !dragging
    val scrimAlpha by animateFloatAsState(if (modal) 1f else 0f, label = "widget shop scrim")
    val scrimColor = BottomSheetDefaults.ScrimColor
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(modal) {
        if (modal) {
            snapshotFlow { sheetState.hasExpandedState }.first { it }
            sheetState.expand()
        } else sheetState.hide()
    }
    LaunchedEffect(modal) {
        if (modal) {
            snapshotFlow { sheetState.currentValue == SheetValue.Hidden && sheetState.targetValue == SheetValue.Hidden }
                .dropWhile { it }.first { it }
            close()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxSheetHeight = maxHeight * 0.76f
        // Keep the modal and the drop target in the same Android window, so the drag stays local.
        BottomSheetScaffold(
            scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState),
            sheetPeekHeight = 0.dp,
            sheetContainerColor = AppColors.SurfaceOpaque,
            sheetContentColor = AppColors.TextPrimary,
            containerColor = Color.Transparent,
            sheetShape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = AppSurfaceCorner, topEnd = AppSurfaceCorner),
            sheetDragHandle = { if (open) BottomSheetDefaults.DragHandle() },
            sheetSwipeEnabled = modal,
            sheetContent = {
                if (open || sheetState.isVisible) {
                    HomeWidgetShop(
                        widgets, layout, session, onAdd,
                        Modifier.heightIn(max = maxSheetHeight)
                            .semantics { if (modal) paneTitle = "小组件商店" else hideFromAccessibility() },
                    )
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().then(if (modal) Modifier.clearAndSetSemantics {} else Modifier)) {
                    content()
                }
                if (modal || scrimAlpha > 0f) {
                    val scrim = Modifier.fillMaxSize().background(scrimColor.copy(alpha = scrimColor.alpha * scrimAlpha))
                    Box(if (modal) scrim.clickable(onClickLabel = "关闭小组件商店", onClick = onClose) else scrim)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeWidgetShop(
    widgets: List<HomeWidget>,
    layout: HomeWidgetLayout,
    session: Any,
    onAdd: (HomeWidgetId) -> Unit,
    modifier: Modifier = Modifier,
) {
    var category by rememberSaveable { mutableStateOf<HomeWidgetCategory?>(null) }
    val added = widgets.count { it.id.key !in layout.hidden }
    Column(modifier.fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("小组件商店", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text("已添加 $added / 共 ${widgets.size}", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        LazyRow(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(listOf(null) + HomeWidgetCategory.entries) { filter ->
                FilterChip(
                    modifier = Modifier.heightIn(min = 48.dp),
                    selected = category == filter,
                    onClick = { category = filter },
                    label = { Text(filter?.label ?: "全部", maxLines = 1) },
                    colors = FilterChipDefaults.filterChipColors(
                        labelColor = AppColors.TextPrimary,
                        selectedContainerColor = AppColors.Accent,
                        selectedLabelColor = AppColors.OnAccent,
                    ),
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(widgets.filter { category == null || it.id.category == category }, key = { it.id.key }) { widget ->
                HomeWidgetShopTile(widget, widget.id.key !in layout.hidden, session, onAdd)
            }
        }
    }
}

@Composable
private fun HomeWidgetShopTile(widget: HomeWidget, added: Boolean, session: Any, onAdd: (HomeWidgetId) -> Unit) {
    val id = widget.id
    val source = if (added) Modifier else Modifier.dragAndDropSource { _ ->
        DragAndDropTransferData(
            clipData = ClipData(ClipDescription("首页小组件", arrayOf(HomeWidgetDragMime)), ClipData.Item(id.key)),
            localState = HomeWidgetTransfer(session, id),
        )
    }
    AppSurface(Modifier.fillMaxWidth().then(source)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .background(AppColors.ChipIdle, AppSurfaceShape).padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) { widget.preview() }
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(id.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(id.description, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                }
                if (added) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, "已添加${id.title}", tint = AppColors.AccentInk)
                    }
                } else {
                    IconButton(onClick = { onAdd(id) }, modifier = Modifier.size(48.dp)) {
                        Box(Modifier.size(28.dp).background(AppColors.Accent, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, "添加${id.title}", tint = AppColors.OnAccent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WidgetPreview(text: String, detail: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text, color = AppColors.TextPrimary, style = MaterialTheme.typography.bodyMedium,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun HomeWidgetPanel(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    AppSurface(Modifier.fillMaxWidth(), onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}
