package cn.tonglu.app.widget

import android.content.Context
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class WidgetAppearanceTest {
    @Test
    fun `默认外观和以前一样`() {
        // 场景：老用户没有保存过外观，读取今日课表外观，应保持跟随主题、不透明 100、圆角 20，不引用背景图（issue #066）
        val context = RuntimeEnvironment.getApplication()
        val style = WidgetAppearanceStore.read(context, "Today")
        assertEquals(WidgetBackgroundMode.Theme, style.backgroundMode)
        assertEquals(100, style.opacityPercent)
        assertEquals(20, style.radiusDp)
        assertNull(style.imageFile)
    }

    @Test
    fun `图片背景参数能存能读且会夹范围`() {
        // 场景：保存图片背景并设暗化 40、模糊 60、圆角 24，读回一致；暗化设到 100 或 -5 时夹到 70 / 0（issue #066）
        val context = RuntimeEnvironment.getApplication()
        val file = File(context.filesDir, "widget-bg/Today.webp")
        WidgetAppearanceStore.save(context, "Today", WidgetAppearance(
            radiusDp = 24,
            backgroundMode = WidgetBackgroundMode.Image,
            preset = WidgetBackgroundPreset.Orange,
            darkenPercent = 40,
            blurPercent = 60,
            imageFile = file.absolutePath,
            imagePicked = true,
        ))
        val read = WidgetAppearanceStore.read(context, "Today")
        assertEquals(WidgetBackgroundMode.Image, read.backgroundMode)
        assertEquals(WidgetBackgroundPreset.Orange, read.preset)
        assertEquals(40, read.darkenPercent)
        assertEquals(60, read.blurPercent)
        assertEquals(24, read.radiusDp)
        assertEquals(file.absolutePath, read.imageFile)
        assertTrue(read.imagePicked)

        WidgetAppearanceStore.save(context, "Today", read.copy(darkenPercent = 100))
        assertEquals(70, WidgetAppearanceStore.read(context, "Today").darkenPercent)
        WidgetAppearanceStore.save(context, "Today", read.copy(darkenPercent = -5))
        assertEquals(0, WidgetAppearanceStore.read(context, "Today").darkenPercent)
        assertEquals(70, WidgetAppearance(darkenPercent = 100).normalized().darkenPercent)
        assertEquals(0, WidgetAppearance(darkenPercent = -5).normalized().darkenPercent)
    }

    @Test
    fun `切回跟随主题不再用图片`() {
        // 场景：先保存图片背景并写入背景文件，再切回跟随主题，读回应回到主题且清空图片引用、删除背景文件（issue #066）
        val context = RuntimeEnvironment.getApplication()
        val target = File(context.filesDir, "widget-bg/Today.webp")
        val source = File(context.filesDir, "widget-bg/Today-source.webp")
        target.parentFile?.mkdirs()
        target.writeBytes(byteArrayOf(1, 2, 3))
        source.writeBytes(byteArrayOf(4, 5, 6))
        WidgetAppearanceStore.save(context, "Today", WidgetAppearance(
            backgroundMode = WidgetBackgroundMode.Image,
            imageFile = target.absolutePath,
            imagePicked = true,
        ))
        assertTrue(target.exists())
        WidgetAppearanceStore.save(context, "Today", WidgetAppearance(backgroundMode = WidgetBackgroundMode.Theme))
        val read = WidgetAppearanceStore.read(context, "Today")
        assertEquals(WidgetBackgroundMode.Theme, read.backgroundMode)
        assertNull(read.imageFile)
        assertFalse(target.exists())
        assertFalse(source.exists())
    }
}
