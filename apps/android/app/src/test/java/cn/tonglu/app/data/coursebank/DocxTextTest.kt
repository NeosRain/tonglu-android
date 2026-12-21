package cn.tonglu.app.data.coursebank

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Test

class DocxTextTest {
    private fun docx(body: String): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(("""<?xml version="1.0" encoding="UTF-8"?>""" +
                """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""" +
                body + "</w:body></w:document>").toByteArray())
            zip.closeEntry()
        }
    }.toByteArray()

    @Test fun `段落表格和高亮都读出`() {
        // 场景：Word 里有普通段落、带高亮答案的段落、红字和一张两格的表，按顺序一行一段读出，高亮带【标记】，红字（多半是题号标题）不标
        val bytes = docx(
            "<w:p><w:r><w:t>1.遥感的英文是</w:t></w:r></w:p>" +
            "<w:p><w:r><w:t xml:space=\"preserve\">答案：</w:t></w:r>" +
            "<w:r><w:rPr><w:highlight w:val=\"green\"/></w:rPr><w:t>B</w:t></w:r></w:p>" +
            "<w:p><w:r><w:rPr><w:color w:val=\"FF0000\"/></w:rPr><w:t>正确</w:t></w:r></w:p>" +
            "<w:tbl><w:tr><w:tc><w:p><w:r><w:t>专题一</w:t></w:r></w:p></w:tc>" +
            "<w:tc><w:p><w:r><w:t>30</w:t></w:r></w:p></w:tc></w:tr></w:tbl>" +
            "<w:p></w:p>")
        assertEquals("1.遥感的英文是\n答案：【标记：B】\n正确\n专题一\n30", DocxText.text(bytes))
    }
}
