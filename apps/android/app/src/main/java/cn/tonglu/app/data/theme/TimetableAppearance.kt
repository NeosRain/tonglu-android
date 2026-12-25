package cn.tonglu.app.data.theme

internal enum class TimetableBackground { Theme, Solid, Photo }
internal enum class TimetableTextColor { Auto, Light, Dark }

internal enum class TimetableCellStyle(val label: String) {
    Lined("格线"),
    Solid("实色"),
    Glass("玻璃"),
    Bar("色条");

    fun defaultDepth(hasPhoto: Boolean): Int = when (this) {
        Lined -> 16
        Solid -> 100
        Glass -> if (hasPhoto) 38 else 9
        Bar -> 18
    }

    val depthRange: IntRange
        get() = when (this) {
            Lined -> 8..60
            Solid -> 40..100
            Glass -> 5..70
            Bar -> 8..60
        }

    val defaultGrid: Boolean get() = this == Lined
}

private fun defaultStyle(background: TimetableBackground): TimetableCellStyle =
    if (background == TimetableBackground.Theme) TimetableCellStyle.Lined else TimetableCellStyle.Glass

internal data class TimetableAppearance(
    val background: TimetableBackground = TimetableBackground.Theme,
    val shade: Int = 2,
    val customArgb: Int? = null,
    val blur: Int = 0,
    val dim: Int? = null,
    val textColor: TimetableTextColor = TimetableTextColor.Auto,
    val style: TimetableCellStyle = defaultStyle(background),
    val depth: Int = style.defaultDepth(background == TimetableBackground.Photo),
    val cellHeight: Int = 56,
    val corner: Int = 14,
    val fontPercent: Int = 100,
    val showLocation: Boolean = true,
    val showTeacher: Boolean = true,
    val grid: Boolean = style.defaultGrid,
    val gridCustomized: Boolean = false,
) {
    // 展开页保留文字、网格和透明度偏好，背景只在首页卡片（含预览）渲染。
    fun forSurface(homeCard: Boolean): TimetableAppearance =
        if (homeCard) this else copy(background = TimetableBackground.Theme, dim = null)

    fun withStyle(style: TimetableCellStyle): TimetableAppearance = copy(
        style = style,
        depth = style.defaultDepth(background == TimetableBackground.Photo),
        grid = style.defaultGrid,
        gridCustomized = false,
    )

    fun dimPercent(dark: Boolean): Int = dim ?: when (background) {
        TimetableBackground.Theme -> 0
        TimetableBackground.Solid -> if (dark) 28 else 0
        TimetableBackground.Photo -> if (dark) 35 else 16
    }

    fun encode(): String =
        listOf(
            background.name, shade, customArgb ?: "", blur, dim ?: "", "", textColor.name, grid,
            style.name, depth, cellHeight, corner, fontPercent, showLocation, showTeacher, gridCustomized,
        )
            .joinToString("|")

    companion object {
        const val KEY = "timetable_appearance"
        const val SHADE_COUNT = 6

        fun decode(saved: String?): TimetableAppearance {
            if (saved == null) return TimetableAppearance()
            val fields = saved.split('|')
            if (fields.size < 8) return TimetableAppearance()
            val background = TimetableBackground.entries.firstOrNull { it.name == fields.getOrNull(0) }
                ?: TimetableBackground.Theme
            val style = TimetableCellStyle.entries.firstOrNull { it.name == fields.getOrNull(8) }
                ?: defaultStyle(background)
            val hasPhoto = background == TimetableBackground.Photo
            val legacyGrid = fields.getOrNull(7)?.toBooleanStrictOrNull()
            val current = fields.size >= 16
            return TimetableAppearance(
                background = background,
                shade = fields.getOrNull(1)?.toIntOrNull()?.coerceIn(0, SHADE_COUNT - 1) ?: 2,
                customArgb = fields.getOrNull(2)?.toIntOrNull()?.or(0xFF000000.toInt()),
                blur = fields.getOrNull(3)?.toIntOrNull()?.coerceIn(0, 25) ?: 0,
                dim = fields.getOrNull(4)?.toIntOrNull()?.coerceIn(0, 70),
                textColor = TimetableTextColor.entries.firstOrNull { it.name == fields.getOrNull(6) }
                    ?: TimetableTextColor.Auto,
                style = style,
                depth = if (current) {
                    fields.getOrNull(9)?.toIntOrNull()?.coerceIn(style.depthRange)
                        ?: style.defaultDepth(hasPhoto)
                } else {
                    style.defaultDepth(hasPhoto)
                },
                cellHeight = fields.getOrNull(10)?.toIntOrNull()?.coerceIn(48, 88) ?: 56,
                corner = fields.getOrNull(11)?.toIntOrNull()?.coerceIn(0, 16) ?: 14,
                fontPercent = fields.getOrNull(12)?.toIntOrNull()?.coerceIn(85, 130) ?: 100,
                showLocation = fields.getOrNull(13)?.toBooleanStrictOrNull() ?: true,
                showTeacher = fields.getOrNull(14)?.toBooleanStrictOrNull() ?: true,
                grid = when {
                    !current -> if (legacyGrid == true) true else style.defaultGrid
                    else -> fields.getOrNull(7)?.toBooleanStrictOrNull() ?: style.defaultGrid
                },
                gridCustomized = if (current) fields.getOrNull(15)?.toBooleanStrictOrNull() ?: false else legacyGrid == true,
            )
        }
    }
}
