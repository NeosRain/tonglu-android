package cn.tonglu.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import cn.tonglu.app.data.avatarAddress
import coil3.compose.AsyncImage

internal sealed interface AvatarFace {
    data object Person : AvatarFace
    data class Initial(val text: String) : AvatarFace
}

/** 没有头像图片时画什么：没起昵称（含默认的「同学」）用人像，否则用昵称首字。 */
internal fun avatarFace(name: String?): AvatarFace {
    val text = name?.trim().orEmpty()
    if (text.isEmpty() || text == "同学") return AvatarFace.Person
    return AvatarFace.Initial(String(Character.toChars(text.codePointAt(0))))
}

@Composable
internal fun UserAvatar(name: String?, path: String?, modifier: Modifier = Modifier) {
    Surface(modifier.clip(CircleShape), shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = .10f)) {
        Box(contentAlignment = Alignment.Center) {
            when (val face = avatarFace(name)) {
                AvatarFace.Person -> Icon(Icons.Outlined.Person, null, Modifier.fillMaxSize(.6f),
                    tint = MaterialTheme.colorScheme.primary)
                is AvatarFace.Initial -> Text(face.text, color = MaterialTheme.colorScheme.primary)
            }
            avatarAddress(path)?.let { AsyncImage(it, "头像", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
    }
}
