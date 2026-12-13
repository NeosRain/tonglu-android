package cn.tonglu.app.ui.community

import androidx.compose.ui.unit.Dp
import kotlin.math.abs

internal fun communityBottomPadding(navigation: Dp, inset: Dp) =
    maxOf(navigation, inset) + CommunityPostFabClearance

internal class BannerGesture {
    private var horizontal: Boolean? = null

    // 使用相对按下位置的总位移，越过系统阈值后本次手势不再换向。
    fun move(x: Float, y: Float, slop: Float): Boolean {
        if (horizontal == null && maxOf(abs(x), abs(y)) > slop) horizontal = abs(x) > abs(y)
        return horizontal == true
    }
}

internal fun bannerCanAdvance(held: Boolean, scrolling: Boolean) = !held && !scrolling
