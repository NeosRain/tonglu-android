package cn.tonglu.app.data

import android.content.Context
import java.io.IOException

internal fun startupOwnerBucket(owner: String): String =
    java.security.MessageDigest.getInstance("SHA-256").digest(owner.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }

/** 动画开关仍只保存在本机，按身份分桶。 */
internal class StartupAppearanceStore(context: Context, owner: String) {
    private val key = "enabled_${startupOwnerBucket(owner)}"
    private val prefs = context.getSharedPreferences("tonglu_startup", Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(key, true)

    fun setEnabled(enabled: Boolean) {
        if (!prefs.edit().putBoolean(key, enabled).commit()) throw IOException("启动动画设置未保存")
    }
}
