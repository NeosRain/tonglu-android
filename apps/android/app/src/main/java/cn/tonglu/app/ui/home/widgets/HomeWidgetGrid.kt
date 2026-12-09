package cn.tonglu.app.ui.home.widgets

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors
import cn.tonglu.app.ui.LocalMainNavigationBottomPadding
import cn.tonglu.app.ui.OverlayDismissGuard
import cn.tonglu.app.ui.glass.BindMainTopBarScroll
import cn.tonglu.app.ui.glass.GlassActionPanel
import cn.tonglu.app.ui.glass.GlassPanelStyle
import cn.tonglu.app.ui.glass.LocalGlassBaseBackdrop
import cn.tonglu.app.ui.glass.topBarScrollPx
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import top.yukonga.miuix.kmp.shader.isRuntimeShaderSupported

internal val HomeWidgetType.title get() = when (this) {
    HomeWidgetType.SCHEDULE -> "今日课表"
    HomeWidgetType.CLASSROOM -> "空教室"
    HomeWidgetType.CALENDAR -> "日历"
    HomeWidgetType.EXAM -> "考试倒计时"
    HomeWidgetType.COMMUNITY -> "社区精选"
    HomeWidgetType.TOOLS -> "常用工具"
    HomeWidgetType.DIARY -> "日记／习惯"
}

internal val HomeWidgetSize.label get() = when (this) {
    HomeWidgetSize.SMALL -> "小"
    HomeWidgetSize.MEDIUM -> "中"
    HomeWidgetSize.WIDE -> "宽"
    HomeWidgetSize.LARGE -> "大"
}

@Composable
internal fun HomeWidgetEditButton(
    editor: HomeWidgetEditor,
    enabled: Boolean,
    contentColor: Color,
) {
    TextButton(
        onClick = { if (editor.editing) editor.finish() else editor.begin() },
        enabled = enabled && editor.canEdit,
        colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) { Text(if (editor.editing) "完成" else "编辑") }
}

@Composable
internal fun HomeWidgetGrid(
    editor: HomeWidgetEditor,
    active: Boolean,
    columns: Int,
    topInset: Dp,
    beforeWidgets: LazyGridScope.() -> Unit,
    afterWidgets: LazyGridScope.() -> Unit,
    content: @Composable (HomeWidgetItem) -> Unit,
) {
    val editing = editor.editing
    var library by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(active, editing) {
        if (active && editing) focus.clearFocus()
        else library = false
    }
    BackHandler(active && editing && !library) { editor.finish() }
    if (library && active && editing) {
        HomeWidgetLibrary(
            editor.layout.items.map { it.type }.toSet(),
            onDismiss = { OverlayDismissGuard.arm(); library = false },
            onAdd = { type ->
                editor.update { it.add(type) }
                OverlayDismissGuard.arm()
                library = false
            },
        )
    }

    val spacing = 8.dp
    val gutter = 12.dp
    val bottom = LocalMainNavigationBottomPadding.current
    val padding = PaddingValues(start = gutter, end = gutter, top = topInset + 8.dp,
        bottom = bottom + if (editing) 52.dp else 0.dp)
    val gridState = rememberLazyGridState()
    BindMainTopBarScroll { gridState.topBarScrollPx() }
    val reorder = rememberReorderableLazyGridState(gridState, scrollThresholdPadding = padding) { from, to ->
        editor.update { layout ->
            layout.move((from.key as String).removePrefix("widget:"), (to.key as String).removePrefix("widget:"))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cell = (maxWidth - gutter * 2 - spacing * (columns - 1)) / columns
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            editor.error?.let { error ->
                item(key = "widget-layout-error", span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(error, color = AppColors.Danger, modifier = Modifier.weight(1f))
                        if (!editor.loaded) TextButton(onClick = editor::retryLoad) { Text("重试") }
                    }
                }
            }
            if (!editing) beforeWidgets()
            items(editor.layout.items, key = { "widget:${it.id}" }, span = { GridItemSpan(it.size.columns) }) { item ->
                val key = "widget:${item.id}"
                ReorderableItem(reorder, key, enabled = editing && editor.canEdit) { dragging ->
                    val height = cell * item.size.rows + spacing * (item.size.rows - 1)
                    HomeWidgetTile(
                        item, height, editing, dragging,
                        dragHandle = Modifier.draggableHandle(enabled = editing && editor.canEdit),
                        canEdit = editor.canEdit,
                        onEdit = editor::begin,
                        onRemove = { editor.update { it.remove(item.id) } },
                        onResize = { editor.update { it.resize(item.id) } },
                    ) { content(item) }
                }
            }
            if (!editing) {
                if (editor.layout.items.isEmpty()) {
                    item(key = "empty-widgets", span = { GridItemSpan(maxLineSpan) }) {
                        TextButton(enabled = editor.canEdit, onClick = { editor.begin(); library = true }) { Text("添加小组件") }
                    }
                }
                afterWidgets()
            }
        }
        if (editing) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottom),
                color = AppColors.SurfaceOpaque,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 4.dp,
            ) {
                TextButton(onClick = { library = true }, enabled = editor.canEdit) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("添加小组件", color = AppColors.AccentInk)
                }
            }
        }
    }
}

@Composable
private fun HomeWidgetTile(
    item: HomeWidgetItem,
    height: Dp,
    editing: Boolean,
    dragging: Boolean,
    dragHandle: Modifier,
    canEdit: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onResize: () -> Unit,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val base = LocalGlassBaseBackdrop.current
    val glassSupported = remember { Build.VERSION.SDK_INT >= 33 && isRuntimeShaderSupported() }
    val style = GlassPanelStyle.Default.copy(surfaceAlpha = .84f, blurDp = 8f)
    val inEdit by rememberUpdatedState(editing)
    val canStartEdit by rememberUpdatedState(canEdit)
    val edit by rememberUpdatedState(onEdit)
    val tile = Modifier.fillMaxWidth()
        // Observe the initial pass so interactive content can still receive ordinary taps and scrolls.
        .pointerInput(item.id) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (inEdit || !canStartEdit) return@awaitEachGesture
                val interrupted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.first { it.id == down.id }
                        if (!change.pressed || event.changes.size != 1 ||
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) return@withTimeoutOrNull true
                    }
                }
                if (interrupted == null) {
                    edit()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
        }.semantics {
            if (!editing && canEdit) onLongClick("编辑${item.type.title}") { onEdit(); true }
        }.then(if (editing) Modifier.border(if (dragging) 2.dp else 1.dp, AppColors.AccentInk, shape) else Modifier)

    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().height(height).clipToBounds()) {
            Box(Modifier.matchParentSize().then(if (editing) Modifier.alpha(.45f).clearAndSetSemantics { } else Modifier)) {
                content()
            }
            if (editing) {
                Box(Modifier.matchParentSize().then(dragHandle).pointerInput(Unit) {
                    awaitEachGesture { awaitFirstDown(requireUnconsumed = false) }
                }
                    .clearAndSetSemantics { contentDescription = "拖动${item.type.title}" }) {
                    Icon(Icons.Outlined.DragIndicator, null, tint = AppColors.TextSecondary,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(18.dp))
                }
                IconButton(onClick = onRemove, enabled = canEdit, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Outlined.Remove, "移除${item.type.title}", tint = AppColors.Danger, modifier = Modifier.size(20.dp))
                }
                if (item.type.sizes.size > 1) {
                    // 单行组件的两个触控区并排留足 48dp，避免尺寸按钮盖住移除按钮。
                    IconButton(
                        onClick = onResize,
                        enabled = canEdit,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = if (height < 96.dp) 48.dp else 0.dp),
                    ) {
                        Icon(Icons.Outlined.OpenInFull, "切换${item.type.title}尺寸，当前${item.size.label}",
                            tint = AppColors.TextPrimary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    CompositionLocalProvider(LocalContentColor provides AppColors.TextPrimary) {
        if (glassSupported && base != null) {
            GlassActionPanel(base, tile, style = style, surfaceColor = AppColors.SurfaceOpaque, shape = shape) { body() }
        } else {
            Surface(tile, shape = shape, color = AppColors.SurfaceOpaque, contentColor = AppColors.TextPrimary) { body() }
        }
    }
}
