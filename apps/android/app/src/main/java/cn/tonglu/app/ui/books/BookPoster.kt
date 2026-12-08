package cn.tonglu.app.ui.books

import java.util.Locale

internal enum class BookPosterFamily { AMBER, COBALT, RED, PINK, EMERALD, YELLOW, VIOLET, CREAM, ORANGE, BLACK }
internal enum class BookPosterMotif { STRIPED_DISC, RINGS, CHECKERBOARD, DOTS, WAVES, NUMBER }

internal data class BookPoster(
    val family: BookPosterFamily,
    val motif: BookPosterMotif,
    val shortTitle: String,
    val number: Int,
)

internal fun bookPoster(isbn: String?, title: String): BookPoster {
    val name = title.trim().uppercase(Locale.ROOT)
    val key = isbn.orEmpty().filter { it.isDigit() || it == 'X' || it == 'x' }
        .uppercase(Locale.ROOT).ifEmpty { name }
    val hash = key.hashCode()
    val family = BookPosterFamily.entries[Math.floorMod(hash, BookPosterFamily.entries.size)]
    val motifHash = Integer.rotateRight(hash * 0x9E3779B9.toInt(), 16)
    val motif = BookPosterMotif.entries[Math.floorMod(motifHash, BookPosterMotif.entries.size)]
    val shortTitle = when {
        "高等数学" in name -> "高数"
        "线性代数" in name -> "线代"
        "概率论" in name -> "概率"
        name.startsWith("C++") -> "C++"
        name.startsWith("C语言") || name.startsWith("C 语言") -> "C语言"
        "英语" in name -> "英语"
        else -> {
            val letters = name.codePoints().filter(Character::isLetterOrDigit).limit(4).toArray()
            val shortened = String(letters, 0, letters.size)
            when (letters.size) {
                0 -> "书目"
                1 -> "《$shortened》"
                else -> shortened
            }
        }
    }
    return BookPoster(family, motif, shortTitle, 10 + Math.floorMod(motifHash, 90))
}

internal fun distinctBookPosters(posters: List<BookPoster>): List<BookPoster> = buildList(posters.size) {
    for (poster in posters) {
        val previous = lastOrNull()
        val family = if (poster.family != previous?.family) poster.family
        else BookPosterFamily.entries[(poster.family.ordinal + 1) % BookPosterFamily.entries.size]
        val motif = if (poster.motif != previous?.motif) poster.motif
        else BookPosterMotif.entries[(poster.motif.ordinal + 1) % BookPosterMotif.entries.size]
        add(poster.copy(family = family, motif = motif))
    }
}
