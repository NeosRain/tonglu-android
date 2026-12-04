package cn.tonglu.app.ui.timetable

import android.content.Context
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import cn.tonglu.app.data.theme.BackgroundImageSlot
import cn.tonglu.app.data.theme.BackgroundImageStore
import cn.tonglu.app.data.theme.TimetableAppearance
import cn.tonglu.app.data.theme.TimetableBackground
import cn.tonglu.app.ui.theme.WallpaperRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal val LocalTimetableAppearance = staticCompositionLocalOf<TimetableAppearanceState?> { null }

internal data class TimetablePhoto(val image: ImageBitmap, val luminance: Float)

internal class TimetableAppearanceState(context: Context) {
    private val prefs = context.getSharedPreferences("tonglu_settings", Context.MODE_PRIVATE)
    val images = BackgroundImageStore(context, BackgroundImageSlot.Timetable)
    var settings by mutableStateOf(TimetableAppearance.decode(prefs.all[TimetableAppearance.KEY] as? String))
        private set
    var photoFile by mutableStateOf<File?>(null)
        private set
    var photo by mutableStateOf<TimetablePhoto?>(null)
        private set
    var photoError by mutableStateOf<String?>(null)
        private set
    var photoRecordLoaded by mutableStateOf(false)
        private set
    var compactViewport by mutableStateOf(IntSize.Zero)
    var expandedViewport by mutableStateOf(IntSize.Zero)

    fun update(value: TimetableAppearance) {
        if (value == settings) return
        settings = value
        prefs.edit().putString(TimetableAppearance.KEY, value.encode()).apply()
    }

    fun usePhoto(file: File) {
        photoRecordLoaded = true
        photoFile = file
        photo = null
        photoError = null
        update(settings.copy(background = TimetableBackground.Photo))
    }

    suspend fun restoreDefaults(): String? {
        val note = withContext(Dispatchers.IO) { images.remove() }
        photoRecordLoaded = true
        photoFile = null
        photo = null
        photoError = null
        update(TimetableAppearance())
        return note
    }

    @Composable
    fun LoadPhoto() {
        LaunchedEffect(this) {
            if (photoRecordLoaded) return@LaunchedEffect
            try {
                val stored = withContext(Dispatchers.IO) { images.read() }
                if (!photoRecordLoaded) photoFile = stored
            } catch (error: IOException) {
                logPhotoError(error)
            } finally {
                photoRecordLoaded = true
            }
        }
        val file = photoFile
        LaunchedEffect(file, settings.background) {
            if (file == null || settings.background != TimetableBackground.Photo || photo != null) return@LaunchedEffect
            try {
                photo = withContext(Dispatchers.IO) {
                    val bitmap = WallpaperRenderer.decode(file)
                    TimetablePhoto(bitmap.asImageBitmap(), WallpaperRenderer.averageLuminance(bitmap))
                }
            } catch (error: IOException) {
                logPhotoError(error)
            }
        }
    }

    private fun logPhotoError(error: IOException) {
        Log.w("TongluTimetable", "${error.javaClass.simpleName}: ${error.message}")
        photoError = "课表背景图无法读取，请重新选择"
    }
}
