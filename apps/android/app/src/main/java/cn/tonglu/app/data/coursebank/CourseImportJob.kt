package cn.tonglu.app.data.coursebank

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.ai.AiAccountConfig
import cn.tonglu.app.data.ai.AiChat
import cn.tonglu.app.data.ai.AiTurn
import cn.tonglu.app.data.local.AcademicDatabase
import cn.tonglu.app.notify.CourseImportService
import java.io.File
import java.nio.charset.Charset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class CourseImportRow(
    val course: String, val message: String, val running: Boolean = true,
    val count: Int = 0, val pending: Int = 0, val failed: Boolean = false, val published: Boolean = false,
    val progress: Int = if (running) 0 else 100,
) {
    val ready get() = !running && !failed && count > 0
}

internal data class ImportBatch(val rows: List<CourseImportRow>, val notices: List<String>, val running: Boolean)

/** 一门课一门课地转：读文件 → 我的 AI 转题 → 合并去重 → 存成本机题库。一门失败不影响其他门。 */
internal class CourseImporter(private val store: CourseBankStore, private val ask: suspend (String) -> String) {
    private fun decode(bytes: ByteArray): String {
        val utf8 = bytes.decodeToString().removePrefix("﻿")
        return if ('�' in utf8) String(bytes, Charset.forName("GBK")) else utf8
    }

    private fun combine(a: CourseBank, b: CourseBank, prefix: String): CourseBank {
        val ids = b.materials.associate { it.id to prefix + it.id }
        return CourseBank(a.materials + b.materials.map { it.copy(id = ids.getValue(it.id)) },
            a.questions + b.questions.map { q -> q.copy(materialId = q.materialId?.let { ids[it] ?: it }) },
            concepts = a.concepts + b.concepts)
    }

    private fun CourseBank.withTermQuestions(): CourseBank {
        val existing = questions.mapNotNull { it.term }.toSet()
        val added = concepts.filterNot { it.term.trim() in existing }.mapIndexed { i, concept ->
            CourseQuestion("q${questions.size + i + 1}", "short", "名词解释：${concept.term.trim()}",
                reference = concept.definition, tags = concept.tags)
        }
        return copy(questions = questions + added)
    }

    suspend fun run(plan: ImportPlan, files: Map<String, ByteArray>, update: (List<CourseImportRow>) -> Unit): List<CourseImportRow> {
        val rows = plan.courses.map { CourseImportRow(it.name, "等待转换") }.toMutableList()
        update(rows.toList())
        plan.courses.forEachIndexed { index, course ->
            fun show(row: CourseImportRow) { rows[index] = row; update(rows.toList()) }
            val names = course.files.joinToString("、") { it.path.substringAfterLast('/') }
            show(CourseImportRow(course.name, "正在读取文件"))
            try {
                val notes = mutableListOf<String>()
                val texts = mutableListOf<String>()
                val excelKeys = mutableSetOf<String>()
                var formulas = 0
                var images = 0
                var bank = CourseBank(emptyList(), emptyList())
                course.files.forEachIndexed { n, file ->
                    val name = file.path.substringAfterLast('/')
                    try {
                        val bytes = files[file.path] ?: error("文件丢失")
                        when (file.kind) {
                            ImportKind.TEXT -> texts += "=== 文件：$name ===\n" + decode(bytes)
                            ImportKind.DOCX -> DocxText.read(bytes).let { content ->
                                texts += "=== 文件：$name ===\n" + content.text
                                formulas += content.formulas
                                images += content.images
                            }
                            ImportKind.EXCEL -> CourseBankExcel.read(bytes).let { result ->
                                notes += result.errors.map { "$name：$it" }
                                excelKeys += result.bank.questions.map { CourseDedupe.key(it.prompt) }.filter(String::isNotEmpty)
                                bank = combine(bank, result.bank, "x${n + 1}_")
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        notes += "$name 读取失败（${e.message ?: e.javaClass.simpleName}）"
                    }
                }
                var reason = notes.lastOrNull()
                if (formulas > 0 || images > 0) {
                    notes += "有 $formulas 处公式、$images 张图片读不出来，用到的题请对照原文件"
                }
                if (texts.isNotEmpty()) {
                    val result = AiQuestionDraft.generate(texts, progress = { message ->
                        show(rows[index].copy(message = message))
                    }, onPercent = { percent ->
                        show(rows[index].copy(progress = percent))
                    }, ask = ask)
                    notes += result.failures.map { it.message + "（${it.reason}）" }
                    result.failures.lastOrNull()?.let { reason = it.reason }
                    bank = combine(bank, CourseBank(result.materials, result.drafts.map { it.question }, concepts = result.concepts), "")
                }
                val merged = CourseDedupe.mergeWithCount(bank)
                bank = merged.bank
                var doubts = emptyMap<String, Doubt>()
                if (texts.isNotEmpty()) {
                    if (merged.duplicates > 0) notes += "原文重复的 ${merged.duplicates} 题已合并"
                    bank = bank.withTermQuestions()
                    val source = texts.joinToString("\n")
                    val reviewed = SourceRepair.rework(SourceText.review(bank, source, excelKeys), source, { n, all ->
                        show(rows[index].copy(message = "正在核对原文 $n / $all"))
                    }, ask)
                    doubts = reviewed.doubts
                    val fromExcel = reviewed.bank.questions.filter { CourseDedupe.key(it.prompt) in excelKeys }.map { it.id }
                    bank = CalcSteps.fill(reviewed.bank, doubts.keys + fromExcel, { n, all ->
                        show(rows[index].copy(message = "正在补计算步骤 $n / $all"))
                    }, ask)
                    SourceCheck.notice(texts, bank)?.let { notes += it }
                }
                if (bank.questions.isEmpty()) {
                    show(CourseImportRow(course.name, "转换失败：$names" + (reason?.let { " · $it" } ?: " · 没有认出题目"),
                        running = false, failed = true))
                    return@forEachIndexed
                }
                store.saveLocal(course.name, bank, notes, doubts)
                val ids = bank.materials.map { it.id }.toSet()
                val pending = bank.questions.count { DraftQuestion.of(it, ids).pending || it.id in doubts }
                val summary = "${bank.questions.size} 题 · " + if (pending > 0) "$pending 题待确认" else "可发布"
                show(CourseImportRow(course.name, (listOf(summary) + notes).joinToString(" · "),
                    running = false, count = bank.questions.size, pending = pending))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(CourseImportRow(course.name, "转换失败：$names · ${e.message ?: e.javaClass.simpleName}",
                    running = false, failed = true))
            }
        }
        return rows.toList()
    }
}

/** 页面关闭后仍继续。原文件只在转换期间放进缓存目录，转完即删。 */
internal object CourseImportJob {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val states = MutableStateFlow<Map<String, ImportBatch>>(emptyMap())

    fun anyRunning(states: Map<String, ImportBatch>): Boolean = states.values.any { it.running }

    fun clear(owner: String) = states.update { it - owner }

    private fun displayName(app: Context, uri: Uri): String =
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "未命名"

    /** 压缩包外面常套一层总文件夹（如「复习题/遥感/…」），剥掉它，里面的文件夹才是一门门课。 */
    fun unwrap(paths: List<String>): List<String> {
        var current = paths.map { it.replace('\\', '/').trim('/') }.filter(String::isNotEmpty)
        while (current.isNotEmpty() && current.all { '/' in it } &&
            current.map { it.substringBefore('/') }.distinct().size == 1 &&
            current.any { it.substringAfter('/').contains('/') }) {
            current = current.map { it.substringAfter('/') }
        }
        return current
    }

    fun start(store: CourseBankStore, config: AiAccountConfig, uris: List<Uri>) {
        val owner = store.owner
        if (states.value[owner]?.running == true || uris.isEmpty()) return
        fun show(batch: ImportBatch) = states.update { it + (owner to batch) }
        show(ImportBatch(emptyList(), listOf("正在读取文件"), true))
        val app = store.app
        try {
            ContextCompat.startForegroundService(app, Intent(app, CourseImportService::class.java))
        } catch (error: IllegalStateException) {
            Log.w("CourseImport", "无法启动导入前台服务", error)
        } catch (error: SecurityException) {
            Log.w("CourseImport", "导入前台服务权限不足", error)
        }
        scope.launch {
            val notices = mutableListOf<String>()
            var rows = emptyList<CourseImportRow>()
            try {
                check(owner != SessionStore.LOCAL_OWNER && SessionStore.currentOwner(store.app) == owner) { "请先登录当前账号" }
                check(config.ready()) { "请先配置我的 AI" }
                val files = linkedMapOf<String, ByteArray>()
                val paths = mutableListOf<String>()
                for (uri in uris) {
                    val name = displayName(store.app, uri)
                    if (CourseImportPlan.isArchive(name)) {
                        val temp = File(store.app.cacheDir, "course-import-${System.nanoTime()}")
                        try {
                            checkNotNull(store.app.contentResolver.openInputStream(uri)) { "$name 无法打开" }
                                .use { input -> temp.outputStream().use { input.copyTo(it) } }
                            val entries = CourseArchive.read(name, temp)
                            val inner = unwrap(entries.map { it.path })
                            entries.zip(inner).forEach { (entry, path) -> paths += path; files[path] = entry.bytes }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            notices += "$name 解压失败（${e.message ?: e.javaClass.simpleName}）"
                        } finally {
                            temp.delete()
                        }
                    } else {
                        paths += name
                        if (CourseImportPlan.kindOf(name) != null) files[name] =
                            checkNotNull(store.app.contentResolver.openInputStream(uri)) { "$name 无法打开" }.use { it.readBytes() }
                    }
                }
                val timetable = AcademicDatabase.get(store.app).academicDao().courses(owner).map { it.name }.distinct()
                val plan = CourseImportPlan.plan(paths, timetable)
                if (plan.skipped.isNotEmpty())
                    notices += "已跳过 ${plan.skipped.joinToString("、")}。${CourseImportPlan.UNSUPPORTED}"
                if (plan.courses.isEmpty()) notices += "没有可以导入的文件"
                show(ImportBatch(emptyList(), notices.toList(), true))
                rows = CourseImporter(store) { message ->
                    if (SessionStore.currentOwner(store.app) != owner) throw CancellationException("登录账号已切换")
                    AiChat.chat(config, listOf(AiTurn("system", AiQuestionDraft.instruction), AiTurn("user", message)),
                        maxTokens = 8192, temperature = 0.0, jsonMode = true)
                }.run(plan, files) { show(ImportBatch(it, notices.toList(), true)); rows = it }
                show(ImportBatch(rows, notices.toList(), false))
            } catch (e: CancellationException) {
                show(ImportBatch(rows.map { if (it.running) it.copy(running = false, failed = true, message = "已中断") else it },
                    notices + "导入已中断，已转完的课保留在本机", false))
                throw e
            } catch (e: Exception) {
                show(ImportBatch(rows, notices + "导入失败（${e.message ?: e.javaClass.simpleName}）", false))
            }
        }
    }
}
