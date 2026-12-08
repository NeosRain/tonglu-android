package cn.tonglu.app.ui.books

import java.util.Locale

internal enum class BookPosterPalette(
    val paper: Long,
    val ink: Long,
    val accent: Long,
    val subBg: Long,
    val subInk: Long,
    val lightPaper: Boolean = false,
) {
    SWISS_VERMILION(0xFFCF2619, 0xFFFAF6EE, 0xFF141615, 0xFF141615, 0xFFFAF6EE),
    KLEIN_COBALT(0xFF1842C8, 0xFFF7F3E8, 0xFFFFD43B, 0xFFFFD43B, 0xFF101828),
    PENGUIN_CREAM(0xFFF4EDE0, 0xFF141816, 0xFFC83D12, 0xFFC83D12, 0xFFFAF6EE, true),
    BOTANICAL_JADE(0xFF0E6347, 0xFFF4F7F2, 0xFF8CF0BE, 0xFF093B2A, 0xFF8CF0BE),
    BAUHAUS_OCHRE(0xFFF2BE22, 0xFF141514, 0xFFFAF6EC, 0xFF141514, 0xFFF2BE22, true),
    RISO_PLUM(0xFF231934, 0xFFFCE8EF, 0xFFFF6B9B, 0xFFFF6B9B, 0xFF1A1026),
    MINERAL_SLATE(0xFFDCE6E2, 0xFF102820, 0xFF1D4ED8, 0xFF102820, 0xFFDCE6E2, true),
    ESPRESSO_MONO(0xFF161918, 0xFFF3EFE6, 0xFFB6F04A, 0xFFB6F04A, 0xFF121814),
}

internal enum class BookPosterLayout { MARBER_BAND, SWISS_ASYM, OBI_ISSUE }
internal enum class BookPosterMotif {
    STRIPED_DISC, BAUHAUS_BLOCKS, CONCENTRIC_TARGET, HALFTONE_MATRIX, CONSTRUCT_WAVES, ARCHITECT_ARC,
}

internal data class BookPoster(
    val palette: BookPosterPalette,
    val layout: BookPosterLayout,
    val motif: BookPosterMotif,
    val shortTitle: String,
    val subTag: String,
    val codeTag: String,
    val caption: String,
)

private data class BookSubject(val shortTitle: String, val code: String)

private val bookSubjects = mapOf(
    "高等数学" to BookSubject("高数", "MATH·01"),
    "线性代数" to BookSubject("线代", "ALG·06"),
    "概率论" to BookSubject("概率论", "STAT·04"),
    "数据结构" to BookSubject("数据结构", "CS·201"),
    "计算机网络" to BookSubject("计网", "NET·08"),
    "操作系统" to BookSubject("操作系统", "OS·04"),
    "大学英语" to BookSubject("大学英语", "ENG·02"),
    "马克思主义基本原理" to BookSubject("马原", "POL·01"),
    "毛泽东思想和中国特色社会主义" to BookSubject("毛概", "POL·02"),
    "思想道德与法治" to BookSubject("思修", "LAW·01"),
    "中国近现代史纲要" to BookSubject("近代史", "HIS·01"),
    "大学物理" to BookSubject("大物", "PHY·01"),
)

private val volumeSuffix = Regex(
    """[（(]\s*(上|下|上册|下册|全一册|[ⅠⅡⅢⅣⅤ]+|[IV]+)\s*[）)]|(上册|下册|全一册|[ⅠⅡⅢⅣⅤ]+|(?<=[·・：:\s])(?:[上下]|[IV]+))\s*$""",
)
private val editionSuffix = Regex("""第\s*[一二三四五六七八九十百\d]+\s*版""")
private val englishUnit = Regex("""(?:读写|听说)\s*[1-4１-４]""")
private val bracketedText = Regex("""[（(][^）)]*[）)]""")

internal fun bookPoster(isbn: String?, title: String, edition: String? = null, condition: String? = null): BookPoster {
    val name = title.trim().uppercase(Locale.ROOT)
    val key = isbn.orEmpty().filter { it.isDigit() || it == 'X' || it == 'x' }
        .uppercase(Locale.ROOT).ifEmpty { name }
    val hash = key.hashCode()
    val volume = volumeSuffix.find(name)?.groupValues?.drop(1)?.first(String::isNotEmpty)
    val cleanVolume = if (volume == "上" || volume == "下") "${volume}册" else volume
    val editionLabel = edition?.trim()?.takeIf(String::isNotEmpty) ?: editionSuffix.find(name)?.value
    val subject = when {
        name.startsWith("C++") -> BookSubject("C++", "CS·102")
        name.startsWith("C语言") || name.startsWith("C 语言") -> BookSubject("C语言", "CS·101")
        "高等数学" in name && cleanVolume == "下册" -> BookSubject("高数", "MATH·02")
        else -> bookSubjects.entries.firstOrNull { (term, _) -> term in name }?.value
    }
    val subTag = cleanVolume ?: englishUnit.find(name)?.value?.replace(" ", "") ?: editionLabel ?: "校内流转"
    val shortTitle = subject?.shortTitle ?: run {
        val base = bracketedText.replace(editionSuffix.replace(volumeSuffix.replace(name, ""), ""), "")
        val letters = base.codePoints().filter(Character::isLetterOrDigit).limit(4).toArray()
        val text = String(letters, 0, letters.size)
        when (letters.size) {
            0 -> "书目"
            1 -> "《$text》"
            else -> text
        }
    }
    return BookPoster(
        palette = BookPosterPalette.entries[Math.floorMod(hash, BookPosterPalette.entries.size)],
        layout = BookPosterLayout.entries[(hash ushr 3) % BookPosterLayout.entries.size],
        motif = BookPosterMotif.entries[(hash ushr 6) % BookPosterMotif.entries.size],
        shortTitle = shortTitle,
        subTag = subTag,
        codeTag = subject?.code ?: "BOOK·${10 + (hash ushr 9) % 90}",
        caption = listOfNotNull(editionLabel, condition?.takeIf(String::isNotBlank)).joinToString(" · "),
    )
}

internal fun distinctBookPosters(posters: List<BookPoster>, columns: Int = 1): List<BookPoster> =
    buildList(posters.size) {
        val palettes = BookPosterPalette.entries
        val layouts = BookPosterLayout.entries
        val motifs = BookPosterMotif.entries
        posters.forEachIndexed { index, poster ->
            val left = if (columns == 1 || index % columns != 0) lastOrNull() else null
            val top = if (columns > 1 && index >= columns) get(index - columns) else null
            val palette = palettes.indices.firstNotNullOf { offset ->
                palettes[(poster.palette.ordinal + offset) % palettes.size].takeIf {
                    it != left?.palette && it != top?.palette && !(it.lightPaper && left?.palette?.lightPaper == true)
                }
            }
            val motif = motifs.indices.firstNotNullOf { offset ->
                motifs[(poster.motif.ordinal + offset) % motifs.size].takeIf { it != left?.motif && it != top?.motif }
            }
            val layout = if (poster.layout != left?.layout) poster.layout
            else layouts[(poster.layout.ordinal + 1) % layouts.size]
            add(poster.copy(palette = palette, motif = motif, layout = layout))
        }
    }
