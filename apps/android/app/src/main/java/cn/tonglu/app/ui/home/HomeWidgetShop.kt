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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LaunchSource
import cn.tonglu.app.ui.glass.AppSurface
import cn.tonglu.app.ui.glass.AppSurfaceCorner
import cn.tonglu.app.ui.glass.AppSurfaceShape
import cn.tonglu.app.ui.themeColor
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

internal fun shopRecommendations(
    hidden: Set<String>,
    examDays: Int?,
    hasClassroomData: Boolean,
): List<HomeWidgetId> = HomeWidgetId.entries.filter {
    it.key in hidden && (it != HomeWidgetId.Classroom || hasClassroomData)
}.sortedBy {
    when {
        it == HomeWidgetId.Exams && examDays in 0..7 -> 0
        it == HomeWidgetId.Classroom -> 1
        else -> 2
    }
}.take(3)

// 商店预览固定用白字，渐变不随系统明暗或用户强调色切换。
internal val HomeWidgetId.shopColors: List<Color>
    get() = when (this) {
        HomeWidgetId.Context -> listOf(Color(0xFF245BDB), Color(0xFF344CCD))
        HomeWidgetId.Exams -> listOf(Color(0xFFCC470F), Color(0xFFD42545))
        HomeWidgetId.Classroom -> listOf(Color(0xFF007F87), Color(0xFF016785))
        HomeWidgetId.Tomorrow -> listOf(Color(0xFFC53778), Color(0xFFB02A68))
        HomeWidgetId.Community -> listOf(Color(0xFF8040DC), Color(0xFF6030CA))
        HomeWidgetId.Tools -> listOf(Color(0xFF1762D2), Color(0xFF007A9D))
        HomeWidgetId.Quote -> listOf(Color(0xFF008259), Color(0xFF007349))
        HomeWidgetId.Diary -> listOf(Color(0xFF976C00), Color(0xFFA35100))
    }

private val HomeWidgetId.shopIcon
    get() = when (this) {
        HomeWidgetId.Context -> Icons.Rounded.Schedule
        HomeWidgetId.Exams -> Icons.Rounded.Event
        HomeWidgetId.Classroom -> Icons.Rounded.MeetingRoom
        HomeWidgetId.Tomorrow -> Icons.Rounded.WbSunny
        HomeWidgetId.Community -> Icons.Rounded.Forum
        HomeWidgetId.Tools -> Icons.Rounded.Apps
        HomeWidgetId.Quote -> Icons.Rounded.Lightbulb
        HomeWidgetId.Diary -> Icons.Rounded.EditNote
    }

internal data class WidgetPreview(val text: String, val detail: String? = null, val label: String? = null)

internal class HomeWidget(
    val id: HomeWidgetId,
    val preview: @Composable () -> WidgetPreview,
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
    examDays: Int?,
    freeRooms: Int?,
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
                        widgets, layout, session, examDays, freeRooms, onAdd,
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
    examDays: Int?,
    freeRooms: Int?,
    onAdd: (HomeWidgetId) -> Unit,
    modifier: Modifier = Modifier,
) {
    var category by rememberSaveable { mutableStateOf<HomeWidgetCategory?>(null) }
    val added = widgets.count { it.id.key !in layout.hidden }
    val recommendations = shopRecommendations(layout.hidden, examDays, freeRooms != null)
    val grid = rememberLazyGridState()
    Column(modifier.fillMaxWidth().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("小组件商店", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text("已添加 $added / 共 ${widgets.size}", color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = grid,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (recommendations.isNotEmpty()) {
                item(key = "recommendations", span = { GridItemSpan(maxLineSpan) }) {
                    ShopRecommendationPager(recommendations, examDays, freeRooms, onAdd)
                }
            }
            stickyHeader(key = "categories") {
                ShopCategories(category) { filter ->
                    category = filter
                    if (grid.firstVisibleItemIndex > 0) {
                        grid.requestScrollToItem(if (recommendations.isEmpty()) 0 else 1)
                    }
                }
            }
            items(widgets.filter { category == null || it.id.category == category }, key = { it.id.key }) { widget ->
                HomeWidgetShopTile(widget, widget.id.key !in layout.hidden, session, onAdd)
            }
        }
    }
}

@Composable
private fun ShopCategories(category: HomeWidgetCategory?, onSelect: (HomeWidgetCategory?) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().background(AppColors.SurfaceOpaque),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(listOf(null) + HomeWidgetCategory.entries) { filter ->
            FilterChip(
                modifier = Modifier.heightIn(min = 48.dp),
                selected = category == filter,
                onClick = { onSelect(filter) },
                label = { Text(filter?.label ?: "全部", maxLines = 1) },
                shape = CircleShape,
                border = null,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = AppColors.ChipIdle,
                    labelColor = AppColors.TextPrimary,
                    selectedContainerColor = themeColor(Color.Black, Color.White),
                    selectedLabelColor = themeColor(Color.White, Color.Black),
                ),
            )
        }
    }
}

@Composable
private fun ShopRecommendationPager(
    ids: List<HomeWidgetId>,
    examDays: Int?,
    freeRooms: Int?,
    onAdd: (HomeWidgetId) -> Unit,
) {
    val pager = rememberPagerState { ids.size }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(state = pager, pageSpacing = 12.dp, beyondViewportPageCount = ids.lastIndex) { index ->
            val id = ids[index]
            val reason = when {
                id == HomeWidgetId.Exams && examDays in 0..7 -> "考试周推荐"
                id == HomeWidgetId.Classroom -> "本校自习推荐"
                else -> "${id.category.label}推荐"
            }
            val description = when {
                id == HomeWidgetId.Classroom && freeRooms != null -> "当前空闲 $freeRooms 间，查看可用教室"
                id == HomeWidgetId.Exams && examDays == 0 -> "今天有考试，置顶后可在首页查看"
                id == HomeWidgetId.Exams && examDays in 1..7 -> "距最近的考试还有 $examDays 天，置顶后可在首页查看"
                else -> id.description
            }
            val colors = id.shopColors
            Column(
                Modifier.fillMaxWidth().heightIn(min = 150.dp)
                    .background(Brush.linearGradient(colors), AppSurfaceShape)
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(reason, color = Color.White, style = MaterialTheme.typography.labelMedium)
                Text(id.title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(description, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Icon(id.shopIcon, null, Modifier.size(28.dp), tint = Color.White.copy(alpha = .65f))
                    Button(
                        onClick = { onAdd(id) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = colors.first()),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    ) { Text("添加", Modifier.semantics { contentDescription = "添加${id.title}" }) }
                }
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(ids.size) { index ->
                val selected = index == pager.currentPage
                Box(Modifier.size(if (selected) 16.dp else 6.dp, 6.dp)
                    .background(if (selected) AppColors.TextPrimary else AppColors.TextMuted.copy(alpha = .4f), CircleShape))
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
    val preview = widget.preview()
    val colors = id.shopColors
    Column(Modifier.fillMaxWidth().then(source), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 112.dp).background(Brush.linearGradient(colors), AppSurfaceShape)) {
            Icon(id.shopIcon, null, Modifier.align(Alignment.TopEnd).padding(4.dp).size(48.dp),
                tint = Color.Black.copy(alpha = .14f))
            val hasDetail = !preview.detail.isNullOrBlank()
            Column(
                Modifier.padding(start = 10.dp, top = 10.dp, end = 10.dp, bottom = if (hasDetail) 20.dp else 38.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(preview.label ?: id.title, color = Color.White, style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(preview.text, color = Color.White, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (hasDetail) {
                    Text(preview.detail, Modifier.padding(end = 34.dp), color = Color.White, style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val corner = Modifier.align(Alignment.BottomEnd).size(48.dp)
            if (added) {
                Box(corner, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, "已添加${id.title}", tint = Color.White,
                        modifier = Modifier.size(28.dp).background(Color.White.copy(alpha = .25f), CircleShape).padding(5.dp))
                }
            } else {
                IconButton(onClick = { onAdd(id) }, modifier = corner) {
                    Icon(Icons.Rounded.Add, "添加${id.title}", tint = colors.first(),
                        modifier = Modifier.size(28.dp).background(Color.White, CircleShape).padding(4.dp))
                }
            }
        }
        Column(Modifier.padding(horizontal = 2.dp)) {
            Text(id.title, color = AppColors.TextPrimary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(id.description, color = AppColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun HomeWidgetPlaceholder(text: String, detail: String? = null) {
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
