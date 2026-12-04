package cn.tonglu.app.data.storage

import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.util.Log
import java.io.File
import java.io.IOException

internal data class AppStorageUsage(val dataBytes: Long, val cacheBytes: Long, val estimated: Boolean = false)

internal fun appStorageUsage(context: Context): AppStorageUsage {
    val root = File(context.applicationInfo.dataDir)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        try {
            val uuid = context.getSystemService(StorageManager::class.java).getUuidForPath(root)
            val stats = context.getSystemService(StorageStatsManager::class.java)
                .queryStatsForPackage(uuid, context.packageName, Process.myUserHandle())
            return AppStorageUsage((stats.dataBytes - stats.cacheBytes).coerceAtLeast(0L), stats.cacheBytes)
        } catch (error: IOException) {
            Log.w("StorageSpace", "系统存储统计读取失败，改用文件大小估算", error)
        } catch (error: SecurityException) {
            Log.w("StorageSpace", "系统存储统计不可用，改用文件大小估算", error)
        }
    }
    val (caches, data) = root.storageChildren().partition { it.name == "cache" || it.name == "code_cache" }
    return AppStorageUsage(
        dataBytes = data.sumOf(::storageBytes) + context.getExternalFilesDirs(null).filterNotNull().sumOf(::storageBytes),
        cacheBytes = caches.sumOf(::storageBytes) + context.externalCacheDirs.filterNotNull().sumOf(::storageBytes),
        estimated = true,
    )
}
