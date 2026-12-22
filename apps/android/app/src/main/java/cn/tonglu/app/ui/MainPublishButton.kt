package cn.tonglu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal val publishAlignment = Alignment.BottomEnd

internal fun BoxScope.publishModifier(bottomInset: Dp) =
    Modifier.align(publishAlignment).padding(end = 12.dp, bottom = bottomInset + 8.dp)

@Composable
internal fun MainPublishButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val color = AppColors.Accent
    val source = rememberLaunchSource(label, 28.dp, color)
    Box(
        modifier.size(56.dp).shadow(8.dp, CircleShape, ambientColor = color, spotColor = color)
            .launchOrigin(source).clip(CircleShape).background(color)
            .clickable(role = Role.Button, onClickLabel = label) { source.launch(onClick) },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Add, label, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}
