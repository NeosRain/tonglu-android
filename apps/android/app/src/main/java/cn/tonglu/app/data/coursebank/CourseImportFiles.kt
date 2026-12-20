package cn.tonglu.app.data.coursebank

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import cn.tonglu.app.data.readingimport.PdfPageOcr
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class CourseImportFiles(private val app: Context) {
    private fun open(uri: Uri) = checkNotNull(app.contentResolver.openInputStream(uri)) { "文件无法打开" }

    fun csv(uri: Uri) = open(uri).bufferedReader().use { CourseBankCsv.parse(it.readText()) }

    suspend fun read(uris: List<Uri>, pdf: Boolean, warnings: MutableList<String>, progress: (String) -> Unit): String {
        val pages = mutableListOf<String>()
        suspend fun page(index: Int, total: Int, extract: suspend () -> String) {
            currentCoroutineContext().ensureActive()
            progress("正在读取 ${index + 1} / $total")
            try {
                val text = extract().trim()
                if (text.isBlank()) warnings += "第 ${index + 1} 页未识别到文字" else pages += text
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                warnings += "第 ${index + 1} 页读取失败（${e.javaClass.simpleName}）"
            }
        }

        suspend fun ocr(bitmap: android.graphics.Bitmap): String = try {
            val scan = PdfPageOcr.recognizeScan(bitmap)
            warnings += scan.warnings
            PdfPageOcr.layoutText(scan.page)
        } finally {
            bitmap.recycle()
        }

        if (pdf) {
            PDFBoxResourceLoader.init(app)
            open(uris.single()).use { stream ->
                PDDocument.load(stream, MemoryUsageSetting.setupTempFileOnly().setTempDir(app.cacheDir)).use { doc ->
                    val renderer = PDFRenderer(doc)
                    val stripper = PDFTextStripper().apply { sortByPosition = true }
                    repeat(doc.numberOfPages) { i ->
                        page(i, doc.numberOfPages) {
                            stripper.startPage = i + 1
                            stripper.endPage = i + 1
                            val text = try {
                                stripper.getText(doc)
                            } catch (e: java.io.IOException) {
                                warnings += "第 ${i + 1} 页文本读取失败，已转 OCR（${e.javaClass.simpleName}）"
                                ""
                            }
                            text.ifBlank {
                                val box = doc.getPage(i).cropBox
                                ocr(renderer.renderImage(i, min(2200f / box.width, 3200f / box.height)))
                            }
                        }
                    }
                }
            }
        } else {
            uris.forEachIndexed { index, uri ->
                page(index, uris.size) {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    open(uri).use { BitmapFactory.decodeStream(it, null, opts) }
                    opts.inJustDecodeBounds = false
                    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 3200) opts.inSampleSize *= 2
                    ocr(checkNotNull(open(uri).use { BitmapFactory.decodeStream(it, null, opts) }) { "图片无法解码" })
                }
            }
        }
        return pages.joinToString("\n\n")
    }
}
