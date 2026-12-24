package cn.tonglu.app.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 大屏上主页内容的最大宽度，首页除外。 */
internal val MainPageMaxWidth = 960.dp

/** [width] 是去掉侧栏后的整页像素宽度，只在布局阶段读取。 */
private class MainPage(val contentMax: Dp, val width: MutableIntState)

private val LocalMainPage = compositionLocalOf<MainPage?> { null }

/** 主页的整页容器：内容可以限宽居中，顶栏仍能知道整页有多宽。 */
@Composable
internal fun MainPageWidthScope(
    modifier: Modifier = Modifier,
    contentMax: Dp = MainPageMaxWidth,
    content: @Composable BoxScope.() -> Unit,
) {
    val width = remember { mutableIntStateOf(0) }
    val page = remember(contentMax) { MainPage(contentMax, width) }
    CompositionLocalProvider(LocalMainPage provides page) {
        Box(modifier.layout { measurable, constraints ->
            if (constraints.hasBoundedWidth) width.intValue = constraints.maxWidth
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }, contentAlignment = Alignment.TopCenter, content = content)
    }
}

/** 页面限宽时把顶栏向两侧铺满整页，占位仍是限宽后的宽度，不影响下方内容。 */
@Composable
internal fun Modifier.mainHeaderFullWidth(): Modifier {
    val mainPage = LocalMainPage.current ?: return this
    return layout { measurable, constraints ->
        val page = mainPage.width.intValue
        val own = constraints.maxWidth
        val expand = constraints.hasBoundedWidth && own == mainPage.contentMax.roundToPx() && page > own
        val placeable = measurable.measure(
            if (expand) Constraints(page, page, constraints.minHeight, constraints.maxHeight) else constraints,
        )
        val width = if (expand) own else placeable.width
        layout(width, placeable.height) { placeable.place((width - placeable.width) / 2, 0) }
    }
}

/** 铺满整页的顶栏里，控件仍与下方内容对齐。 */
@Composable
internal fun Modifier.mainHeaderContentWidth(): Modifier =
    LocalMainPage.current?.let { widthIn(max = it.contentMax) } ?: this
