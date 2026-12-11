package cn.tonglu.app.ui.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance

internal fun autoInkIsWhite(fill: Color, surface: Color): Boolean {
    val base = fill.compositeOver(surface)
    // 中等深浅的底色上黑字很难辨认，白字对比度达到 3:1 时用白字。
    return (1.05f / (base.luminance() + .05f)) >= 3f
}
