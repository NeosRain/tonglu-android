package cn.tonglu.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.EMAIL_DOMAINS
import cn.tonglu.app.data.emailAssist
import cn.tonglu.app.ui.AppColors

/** 放在邮箱输入框下面：点一下补全后缀；后缀打错时点一下改正。没有可提示的就不占位置。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmailAssistRow(
    email: String,
    enabled: Boolean = true,
    emailOnly: Boolean = true,
    domains: List<String> = EMAIL_DOMAINS,
    onPick: (String) -> Unit,
) {
    val assist = remember(email, emailOnly, domains) { emailAssist(email, emailOnly, domains) }
    val fix = assist.fix
    if (!enabled) return
    if (assist.options.isNotEmpty()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            assist.options.forEach { option ->
                SuggestionChip(
                    onClick = { onPick(option) },
                    label = { Text("@" + option.substringAfter('@'), color = AppColors.AccentInk) },
                    modifier = Modifier.semantics { contentDescription = "填入 $option" },
                )
            }
        }
    } else if (fix != null) {
        TextButton(onClick = { onPick(fix) }, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text("邮箱后缀好像打错了，点这里改成 $fix", color = AppColors.Danger, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
