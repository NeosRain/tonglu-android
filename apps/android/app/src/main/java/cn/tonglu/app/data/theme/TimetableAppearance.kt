package cn.tonglu.app.data.theme

internal enum class TimetableBackground { Theme, Solid, Photo }
internal enum class TimetableTextColor { Auto, Light, Dark }

internal data class TimetableAppearance(
    val background: TimetableBackground = TimetableBackground.Theme,
    val shade: Int = 2,
    val customArgb: Int? = null,
    val blur: Int = 0,
    val dim: Int? = null,
    val opacity: Int = 100,
    val textColor: TimetableTextColor = TimetableTextColor.Auto,
    val grid: Boolean = false,
) {
    // 展开页保留文字、网格和透明度偏好，背景只在首页卡片（含预览）渲染。
    fun forSurface(homeCard: Boolean): TimetableAppearance =
        if (homeCard) this else copy(background = TimetableBackground.Theme, dim = null)

    fun dimPercent(dark: Boolean): Int = dim ?: when (background) {
        TimetableBackground.Theme -> 0
        TimetableBackground.Solid -> if (dark) 28 else 0
        TimetableBackground.Photo -> if (dark) 35 else 16
    }

    fun encode(): String =
        listOf(background.name, shade, customArgb ?: "", blur, dim ?: "", opacity, textColor.name, grid)
            .joinToString("|")

    companion object {
        const val KEY = "timetable_appearance"
        const val SHADE_COUNT = 6

        fun decode(saved: String?): TimetableAppearance {
            val fields = saved?.split('|') ?: return TimetableAppearance()
            return TimetableAppearance(
                background = TimetableBackground.entries.firstOrNull { it.name == fields.getOrNull(0) }
                    ?: TimetableBackground.Theme,
                shade = fields.getOrNull(1)?.toIntOrNull()?.coerceIn(0, SHADE_COUNT - 1) ?: 2,
                customArgb = fields.getOrNull(2)?.toIntOrNull()?.or(0xFF000000.toInt()),
                blur = fields.getOrNull(3)?.toIntOrNull()?.coerceIn(0, 25) ?: 0,
                dim = fields.getOrNull(4)?.toIntOrNull()?.coerceIn(0, 70),
                opacity = fields.getOrNull(5)?.toIntOrNull()?.coerceIn(30, 100) ?: 100,
                textColor = TimetableTextColor.entries.firstOrNull { it.name == fields.getOrNull(6) }
                    ?: TimetableTextColor.Auto,
                grid = fields.getOrNull(7) == "true",
            )
        }
    }
}
