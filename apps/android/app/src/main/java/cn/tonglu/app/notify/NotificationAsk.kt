package cn.tonglu.app.notify

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import cn.tonglu.app.ui.OriginAlertDialog

/** 系统 13 以下没有通知运行时权限，一律视为已允许。 */
internal fun notificationsGranted(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/** 该不该先弹说明再要通知权限：有了课程才自动问一次，用户主动打开课前提醒时可以再问。 */
internal fun shouldAskNotificationPermission(
    granted: Boolean, askedBefore: Boolean, hasCourses: Boolean, remindEnabled: Boolean, userInitiated: Boolean,
): Boolean = !granted && remindEnabled && (userInitiated || hasCourses && !askedBefore)

@Composable
internal fun NotificationAskDialog(onAllow: () -> Unit, onLater: () -> Unit) {
    OriginAlertDialog(
        onDismissRequest = onLater,
        title = { Text("上课前提醒你") },
        text = { Text("允许通知后，上课前会提醒你，下载和录音进度也会显示在通知栏。") },
        confirmButton = { TextButton(onClick = { closeWith(onAllow) }) { Text("允许") } },
        dismissButton = { TextButton(onClick = this::dismiss) { Text("以后再说") } },
    )
}
