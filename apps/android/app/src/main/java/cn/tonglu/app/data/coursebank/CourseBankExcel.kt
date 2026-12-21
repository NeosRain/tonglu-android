package cn.tonglu.app.data.coursebank

import java.io.ByteArrayInputStream
import java.io.OutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.dhatim.fastexcel.Workbook
import org.w3c.dom.Element

data class ExcelImport(val bank: CourseBank, val errors: List<String>)

/**
 * 本 App 的题库表格。写用 fastexcel；读只认我们自己导出的这种表，
 * 用系统自带的 XML 解析读题库表和可选的概念表（fastexcel-reader 依赖 StAX，Android 没有）。
 */
object CourseBankExcel {
    val HEADER = listOf("题型", "题干", "选项", "答案", "得分点", "解析", "章节", "材料")
    private val conceptHeader = listOf("编号", "概念", "解释", "章节")
    private const val S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"

    private fun CourseQuestion.answerCell(): String = when (type) {
        "single", "multi" -> choices.joinToString("") { if (it in 0..25) ('A' + it).toString() else "" }
        "judge" -> judge?.let { if (it) "对" else "错" }.orEmpty()
        "blank" -> blanks.joinToString("|") { it.joinToString("；") }
        else -> reference.orEmpty()
    }

    fun write(bank: CourseBank, out: OutputStream) {
        val materials = bank.materials.associate { it.id to it.content }
        val book = Workbook(out, "TongluCampus", "1.0")
        val sheet = book.newWorksheet("题库")
        HEADER.forEachIndexed { c, title -> sheet.value(0, c, title) }
        bank.questions.forEachIndexed { i, q ->
            val row = i + 1
            listOf(courseTypes[q.type] ?: q.type, q.prompt, q.options.joinToString("|"), q.answerCell(),
                q.points.joinToString("|"), q.explanation.orEmpty(), q.tags.joinToString("|"),
                q.materialId?.let(materials::get).orEmpty(),
            ).forEachIndexed { c, value -> if (value.isNotEmpty()) sheet.value(row, c, value) }
        }
        if (bank.concepts.isNotEmpty()) {
            val concepts = book.newWorksheet("概念")
            conceptHeader.forEachIndexed { c, title -> concepts.value(0, c, title) }
            bank.concepts.forEachIndexed { i, item ->
                listOf(item.id, item.term, item.definition, item.tags.joinToString("|")).forEachIndexed { c, value ->
                    concepts.value(i + 1, c, value)
                }
            }
        }
        book.finish()
    }

    fun read(bytes: ByteArray): ExcelImport {
        val sheets = sheets(bytes)
        val rows = sheets.first()
        val header = rows.firstOrNull().orEmpty().map(String::trim)
        if (header.take(HEADER.size) != HEADER) return ExcelImport(CourseBank(emptyList(), emptyList()),
            listOf("表头不对：第一行应为「${HEADER.joinToString("、")}」，请用本 App 导出的 Excel"))
        val materials = linkedMapOf<String, CourseMaterial>()
        val questions = mutableListOf<CourseQuestion>()
        val errors = mutableListOf<String>()
        rows.drop(1).forEachIndexed { index, raw ->
            val cells = List(HEADER.size) { raw.getOrElse(it) { "" } }
            if (cells.all(String::isBlank)) return@forEachIndexed
            val name = cells[0].trim().removeSuffix("题")
            val type = courseTypes.entries.find { it.value == name }?.key
            if (type == null) errors += "第 ${index + 2} 行题型「${cells[0]}」不认识，已标为待确认"
            val material = cells[7].takeIf(String::isNotBlank)?.let { content ->
                materials.getOrPut(content) { CourseMaterial("m${materials.size + 1}", content) }.id
            }
            val split = { text: String -> if (text.isBlank()) emptyList() else text.split('|').map(String::trim) }
            val question = CourseQuestion("q${questions.size + 1}", type ?: name, cells[1].trim(),
                options = split(cells[2]), points = split(cells[4]), materialId = material,
                explanation = cells[5].ifBlank { null }, tags = split(cells[6]))
            questions += if (cells[3].isBlank()) question else question.withAnswer(cells[3])
        }
        val concepts = mutableListOf<CourseConcept>()
        val second = sheets.getOrNull(1)
        if (second != null && second.firstOrNull() == conceptHeader) {
            second.drop(1).forEachIndexed { i, row ->
                if (row.size < 3 || row.take(3).any(String::isBlank)) {
                    errors += "概念表第 ${i + 2} 行缺少编号、概念或解释"
                } else {
                    val tags = row.getOrNull(3).orEmpty().split('|').map(String::trim).filter(String::isNotEmpty)
                    concepts += CourseConcept(row[0], row[1], row[2], tags)
                }
            }
        }
        return ExcelImport(CourseBank(materials.values.toList(), questions, concepts = concepts), errors)
    }

    private fun sheets(bytes: ByteArray): List<List<List<String>>> {
        val files = mutableMapOf<String, ByteArray>()
        // fastexcel 写的条目带数据描述符，JDK 的 ZipInputStream 读不了，用 commons-compress。
        ZipArchiveInputStream(ByteArrayInputStream(bytes), "UTF-8", true, true).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (entry.name == "xl/sharedStrings.xml" || entry.name.startsWith("xl/worksheets/sheet"))
                    files[entry.name] = zip.readBytes()
            }
        }
        val names = files.keys.filter { it.startsWith("xl/worksheets/sheet") }
            .sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE }
        check(names.isNotEmpty()) { "不是有效的 Excel 文件" }
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true; isExpandEntityReferences = false }
        fun parse(data: ByteArray) = factory.newDocumentBuilder().parse(ByteArrayInputStream(data))
        val shared = files["xl/sharedStrings.xml"]?.let { data ->
            val items = parse(data).getElementsByTagNameNS(S, "si")
            List(items.length) { (items.item(it) as Element).texts() }
        }.orEmpty()
        return names.take(2).map { rows(parse(files.getValue(it)), shared) }
    }

    private fun Element.texts() = getElementsByTagNameNS(S, "t").let { list ->
        (0 until list.length).joinToString("") { list.item(it).textContent }
    }

    private fun rows(sheet: org.w3c.dom.Document, shared: List<String>): List<List<String>> {
        val rowNodes = sheet.getElementsByTagNameNS(S, "row")
        return List(rowNodes.length) { r ->
            val row = rowNodes.item(r) as Element
            val cells = row.getElementsByTagNameNS(S, "c")
            val values = sortedMapOf<Int, String>()
            for (i in 0 until cells.length) {
                val cell = cells.item(i) as Element
                val column = cell.getAttribute("r").takeWhile(Char::isLetter)
                    .fold(0) { acc, ch -> acc * 26 + (ch.uppercaseChar() - 'A' + 1) } - 1
                val v = cell.getElementsByTagNameNS(S, "v").item(0)?.textContent
                values[if (column < 0) i else column] = when (cell.getAttribute("t")) {
                    "s" -> v?.toIntOrNull()?.let(shared::getOrNull).orEmpty()
                    "inlineStr" -> cell.texts()
                    else -> v.orEmpty()
                }
            }
            val width = (values.keys.maxOrNull() ?: -1) + 1
            List(width) { values[it].orEmpty() }
        }
    }
}
