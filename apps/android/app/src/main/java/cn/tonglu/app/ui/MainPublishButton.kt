package cn.tonglu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
    val source = rememberLaunchSource(label, 10.dp, AppColors.Accent)
    Box(
        modifier.size(64.dp, 48.dp)
            .clickable(role = Role.Button, onClickLabel = label) {
                source.launch(onClick)
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(56.dp, 34.dp).launchOrigin(source)
            .background(AppColors.Accent, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, label, tint = AppColors.OnAccent, modifier = Modifier.size(24.dp))
        }
    }
}
