package cn.tonglu.app.data.coursebank

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * 读 .docx 正文：一个段落一行（表格里的段落也是一行）。
 * 少见的高亮或底纹常常就是答案，用【标记：…】包起来交给 AI。
 * 「少见」按全文字数算：一种高亮/底纹占全文不到 RARE 才标。公式和图片不读。
 */
object DocxText {
    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val RARE = 0.2

    private class Run(val text: String, val style: String?)

    fun text(bytes: ByteArray): String {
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
            .filterNot { inside(it, "txbxContent") }.map(::runs)
        val total = paragraphs.sumOf { p -> p.sumOf { it.text.length } }.coerceAtLeast(1)
        val share = paragraphs.flatten().filter { it.style != null }.groupBy { it.style }
            .mapValues { (_, runs) -> runs.sumOf { it.text.length }.toDouble() / total }
        return paragraphs.mapNotNull { runs ->
            val parts = mutableListOf<Pair<String, Boolean>>()
            for (run in runs) {
                val mark = run.text.isNotBlank() && run.style != null && share.getValue(run.style) < RARE
                if (parts.isNotEmpty() && parts.last().second == mark) parts[parts.lastIndex] = (parts.last().first + run.text) to mark
                else parts += run.text to mark
            }
            parts.joinToString("") { (text, mark) -> if (mark) "【标记：${text.trim()}】" else text }
                .trim().takeIf(String::isNotEmpty)
        }.joinToString("\n")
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

    private fun runElements(e: Element): List<Element> = (0 until e.childNodes.length).map { e.childNodes.item(it) }
        .filterIsInstance<Element>().filter { it.namespaceURI == W }.flatMap {
            when (it.localName) {
                "r" -> listOf(it)
                "hyperlink", "ins", "smartTag", "sdt", "sdtContent", "fldSimple" -> runElements(it)
                else -> emptyList()
            }
        }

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

    private fun runs(p: Element): List<Run> = runElements(p).mapNotNull { run ->
        val text = buildString {
            (0 until run.childNodes.length).map { run.childNodes.item(it) }.filterIsInstance<Element>()
                .filter { it.namespaceURI == W }.forEach {
                    when (it.localName) {
                        "t" -> append(it.textContent)
                        "tab" -> append('\t')
                        "br", "cr" -> append(' ')
                    }
                }
        }
        if (text.isEmpty()) null else Run(text, style(run))
    }
}
