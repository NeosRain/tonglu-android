/*
 * Copyright (c) 2026
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cn.tonglu.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 收起阈值比露出阈值大，避免轻轻一碰就藏 */
private val HideThreshold = 56.dp

/** 手指下拉的露出阈值 */
private val ShowThreshold = 20.dp

/** 露出时累计内容上滚距离，收起时累计手指下拉距离，单位均为 px。 */
internal class BarScrollGate(
    private val hideThreshold: Float,
    private val showThreshold: Float,
) {
    enum class Action { Hide, Show, None }

    private var hidden = false
    private var accumulated = 0f

    fun onPreScroll(fingerY: Float): Action {
        if (!hidden) {
            if (fingerY > 0f) accumulated = 0f
            return Action.None
        }
        accumulated = if (fingerY < 0f) 0f else accumulated + fingerY
        if (accumulated <= showThreshold) return Action.None
        reset()
        return Action.Show
    }

    fun onPostScroll(consumedY: Float): Action {
        if (hidden || consumedY >= 0f) return Action.None
        accumulated -= consumedY
        if (accumulated <= hideThreshold) return Action.None
        hidden = true
        accumulated = 0f
        return Action.Hide
    }

    fun reset() {
        hidden = false
        accumulated = 0f
    }
}

/**
 * 底栏和联动顶栏共用的滚动控制器。
 *
 * 内容实际向上滚动超过 [HideThreshold] 才收起，手指下拉超过 [ShowThreshold] 就露出。
 * 手指反向时重新累计。[connection] 只观察嵌套滚动，不消费位移。
 *
 * 用法：把 [connection] 挂到**页面滚动容器的祖先**上（`Modifier.nestedScroll(connection)`），
 * 再用 [hiddenFraction] 驱动底栏的 `translationY`：
 *
 * ```
 * val barHider = rememberBarAutoHide()
 * Column(Modifier.nestedScroll(barHider.connection)) { ... 各页面 ... }
 * GlassBottomBar(
 *     modifier = Modifier.graphicsLayer { translationY = hideDistancePx * barHider.hiddenFraction }
 * )
 * ```
 *
 * 各页面的滚动容器不同，社区还套了下拉刷新，统一观察嵌套滚动就不用逐页传递 `LazyListState`。
 */
class BarAutoHide internal constructor(
    private val scope: CoroutineScope,
    hideThreshold: Float,
    showThreshold: Float,
) {
    private val gate = BarScrollGate(hideThreshold, showThreshold)
    private val animation = Animatable(0f)

    /** 0f = 完全露出，1f = 完全收起 */
    val hiddenFraction: Float get() = animation.value

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            // 在可折叠页头消费手势前观察下拉，短页面或列表到顶滚不动时也能露出两栏。
            animate(gate.onPreScroll(available.y))
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            animate(gate.onPostScroll(consumed.y))
            return Offset.Zero
        }
    }

    private fun animate(action: BarScrollGate.Action) {
        val target = when (action) {
            BarScrollGate.Action.Hide -> 1f
            BarScrollGate.Action.Show -> 0f
            BarScrollGate.Action.None -> return
        }
        scope.launch {
            animation.animateTo(target, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
        }
    }

    /** 强制立刻放出底栏（换页、进全屏页返回等场景） */
    fun show() {
        gate.reset()
        scope.launch {
            animation.animateTo(0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium))
        }
    }
}

@Composable
fun rememberBarAutoHide(): BarAutoHide {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val hidePx = with(density) { HideThreshold.toPx() }
    val showPx = with(density) { ShowThreshold.toPx() }
    return remember(scope, hidePx, showPx) { BarAutoHide(scope, hidePx, showPx) }
}

/** 底栏收起进度（0 露出，1 收起），给页内顶栏跟着一起收。 */
internal val LocalBarHiddenFraction = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 0f } }
