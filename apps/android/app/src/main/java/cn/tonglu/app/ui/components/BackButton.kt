package cn.tonglu.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cn.tonglu.app.R
import cn.tonglu.app.ui.AppColors

@Composable
internal fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String = stringResource(R.string.navigate_back),
    tint: Color = AppColors.TextPrimary,
    fill: Color = AppColors.SurfaceOpaque,
) {
    val ink = if (enabled) tint else tint.copy(alpha = tint.alpha * .38f)
    IconButton(onClick = onClick, modifier = modifier.size(48.dp), enabled = enabled) {
        Box(
            Modifier.size(38.dp).background(fill, CircleShape)
                .border(1.dp, ink.copy(alpha = ink.alpha * .22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription, Modifier.size(19.dp), tint = ink)
        }
    }
}
