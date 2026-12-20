package cn.tonglu.app.data.coursebank

import android.net.Uri
import cn.tonglu.app.data.ai.AiAccountConfig
import cn.tonglu.app.data.ai.AiChat
import cn.tonglu.app.data.ai.AiTurn
import cn.tonglu.app.data.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob

internal data class ImportProgress(val message: String, val running: Boolean = true, val ready: Boolean = false)

// 页面关闭后仍可继续。每块成功后保存结构化草稿，不保存原文件和 AI 配置。
internal object CourseImportJob {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val states = MutableStateFlow<Map<String, ImportProgress>>(emptyMap())

    fun clear(id: String) = states.update { it - id }

    fun start(store: CourseBankStore, course: String, config: AiAccountConfig, text: String = "",
              files: List<Uri> = emptyList(), pdf: Boolean = false, csv: Boolean = false) {
        val key = store.draftKey(course, null)
        val id = "${store.owner}:$key"
        if (states.value[id]?.running == true) return
        fun show(message: String, running: Boolean = true, ready: Boolean = false) =
            states.update { it + (id to ImportProgress(message, running, ready)) }
        show("正在读取资料")
        scope.launch {
            val warnings = mutableListOf<String>()
            val reader = CourseImportFiles(store.app)
            fun save(bank: CourseBank, notes: List<String>) {
                store.saveDraft(key, LocalDraft(PublishForm(course, "", "", false), bank, notices = notes))
            }
            try {
                if (csv) {
                    val result = reader.csv(files.single())
                    warnings += result.errors
                    if (result.drafts.isNotEmpty()) save(CourseBank(emptyList(), result.drafts.map { it.question }), warnings)
                } else {
                    check(config.ready()) { "请先配置我的 AI" }
                    val source = if (files.isEmpty()) text else reader.read(files, pdf, warnings) { show(it) }
                    val chunks = AiQuestionDraft.chunk(source)
                    show("AI 正在整理题目 · 第 1 / ${chunks.size} 块")
                    val result = AiQuestionDraft.generate(chunks, progress = { n, partial ->
                        val questions = partial.drafts.map { it.question }
                        if (questions.isNotEmpty()) save(CourseBank(partial.materials, questions),
                            warnings + partial.failures.map { it.message + "（${it.reason}）" })
                        val counts = questions.groupingBy { it.type }.eachCount()
                        show("第 ${minOf(n + 1, chunks.size)} / ${chunks.size} 块 · 已识别 ${questions.size} 题\n" +
                            counts.entries.joinToString("  ") { "${courseTypes[it.key] ?: "待确认"} ${it.value}" })
                    }) { chunk ->
                        if (SessionStore.currentOwner(store.app) != store.owner) throw CancellationException("登录账号已切换")
                        AiChat.chat(config, listOf(AiTurn("system", AiQuestionDraft.instruction), AiTurn("user", chunk)),
                            maxTokens = 8192, temperature = 0.2, jsonMode = true)
                    }
                    warnings += result.failures.map { it.message + "（${it.reason}）" }
                }
                val ready = store.readDraft(key) != null
                show(if (ready) "已识别，继续校对" else warnings.joinToString("\n").ifBlank { "未识别到题目" }, false, ready)
            } catch (e: CancellationException) {
                show("识别已中断，已保存的草稿可继续校对", false)
                throw e
            } catch (e: Exception) {
                show("读取资料失败（${e.javaClass.simpleName}）", false)
            }
        }
    }
}
