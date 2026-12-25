package cn.tonglu.app.data.coursebank

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

data class DocxContent(val text: String, val formulas: Int, val images: Int)

/**
 * 读 .docx 正文：一个段落一行（表格里的段落也是一行）。
 * 少见的高亮或底纹常常就是答案，用【标记：…】包起来交给 AI。
 * 「少见」按全文字数算：一种高亮/底纹占全文不到 RARE 才标。
 * 公式和图片不解析内容，只在原位置留下【公式】/【图片】并计数。
 */
object DocxText {
    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val M = "http://schemas.openxmlformats.org/officeDocument/2006/math"
    private const val MC = "http://schemas.openxmlformats.org/markup-compatibility/2006"
    private const val RARE = 0.2
    private const val FORMULA = "【公式】"
    private const val IMAGE = "【图片】"

    private data class Piece(val text: String, val style: String?, val marker: Boolean = false)
    private data class Paragraph(val pieces: List<Piece>, val formulas: Int, val images: Int)

    fun text(bytes: ByteArray): String = read(bytes).text

    fun read(bytes: ByteArray): DocxContent {
        val xml = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }.firstOrNull { it.name == "word/document.xml" }
                ?.let { zip.readBytes() }
        } ?: error("不是有效的 Word 文件")
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        val nodes = doc.getElementsByTagNameNS(W, "p")
        val paragraphs = (0 until nodes.length).map { nodes.item(it) as Element }
            .filterNot { inside(it, "txbxContent") }.map(::collect)
        val total = paragraphs.sumOf { p -> p.pieces.sumOf { if (it.marker) 0 else it.text.length } }.coerceAtLeast(1)
        val share = paragraphs.flatMap { it.pieces }.filter { !it.marker && it.style != null }.groupBy { it.style }
            .mapValues { (_, pieces) -> pieces.sumOf { it.text.length }.toDouble() / total }
        val text = paragraphs.mapNotNull { paragraph ->
            val out = StringBuilder()
            val marked = StringBuilder()
            fun flushMarked() {
                if (marked.isEmpty()) return
                val text = marked.trim()
                if (text.isNotEmpty()) out.append("【标记：").append(text).append('】')
                marked.clear()
            }
            for (piece in paragraph.pieces) {
                if (piece.marker) {
                    flushMarked()
                    out.append(piece.text)
                } else {
                    val mark = piece.text.isNotBlank() && piece.style != null && share.getValue(piece.style) < RARE
                    if (mark) marked.append(piece.text) else {
                        flushMarked()
                        out.append(piece.text)
                    }
                }
            }
            flushMarked()
            out.toString().trim().takeIf(String::isNotEmpty)
        }.joinToString("\n")
        return DocxContent(text, paragraphs.sumOf { it.formulas }, paragraphs.sumOf { it.images })
    }

    private fun inside(node: Node, local: String): Boolean {
        var parent = node.parentNode
        while (parent != null) {
            if (parent.namespaceURI == W && parent.localName == local) return true
            parent = parent.parentNode
        }
        return false
    }

    private fun children(e: Element, local: String) = (0 until e.childNodes.length)
        .map { e.childNodes.item(it) }.filterIsInstance<Element>().filter { it.namespaceURI == W && it.localName == local }

    private fun elementChildren(e: Element) = (0 until e.childNodes.length).map { e.childNodes.item(it) }
        .filterIsInstance<Element>()

    /** 高亮和底纹合成一个样式键。字体颜色不算：资料里彩色字多半是题号和标题，不是答案。 */
    private fun style(run: Element): String? {
        val props = children(run, "rPr").firstOrNull() ?: return null
        val highlight = children(props, "highlight").firstOrNull()?.getAttributeNS(W, "val")
            ?.takeIf { it.isNotEmpty() && it != "none" }
        val shade = children(props, "shd").firstOrNull()?.getAttributeNS(W, "fill")
            ?.takeIf { it.isNotEmpty() && !it.equals("auto", true) && !it.equals("FFFFFF", true) }
        return listOfNotNull(highlight?.let { "h:$it" }, shade?.let { "s:${it.uppercase()}" })
            .joinToString("|").ifEmpty { null }
    }

    private fun collect(paragraph: Element): Paragraph {
        val pieces = mutableListOf<Piece>()
        var formulas = 0
        var images = 0
        fun add(text: String, runStyle: String?) {
            if (text.isNotEmpty()) pieces += Piece(text, runStyle)
        }
        fun walk(element: Element, runStyle: String?) {
            if (element.namespaceURI == M && element.localName in setOf("oMath", "oMathPara")) {
                pieces += Piece(FORMULA, null, marker = true)
                formulas++
                return
            }
            if (element.namespaceURI == MC && element.localName == "AlternateContent") {
                val choice = elementChildren(element).firstOrNull { it.namespaceURI == MC && it.localName == "Choice" }
                    ?: elementChildren(element).firstOrNull { it.namespaceURI == MC && it.localName == "Fallback" }
                if (choice != null) elementChildren(choice).forEach { walk(it, runStyle) }
                return
            }
            if (element.namespaceURI == W) {
                when (element.localName) {
                    "pPr", "rPr", "txbxContent", "del", "moveFrom" -> return
                    "drawing", "pict", "object" -> {
                        pieces += Piece(IMAGE, null, marker = true)
                        images++
                        return
                    }
                    "t" -> {
                        add(element.textContent.orEmpty(), runStyle)
                        return
                    }
                    "tab" -> {
                        add("\t", runStyle)
                        return
                    }
                    "br", "cr" -> {
                        add(" ", runStyle)
                        return
                    }
                    "r" -> {
                        val elementStyle = style(element)
                        elementChildren(element).forEach { walk(it, elementStyle) }
                        return
                    }
                }
            }
            elementChildren(element).forEach { walk(it, runStyle) }
        }
        elementChildren(paragraph).forEach { walk(it, null) }
        return Paragraph(pieces, formulas, images)
    }
}
