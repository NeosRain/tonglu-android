package cn.tonglu.app.data.coursebank

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AiQuestionDraftTest {
    private val firstReply = """
        {"format":2,"questions":[
          {"id":"1","type":"single","prompt":"事物发展的根本原因在于","options":["外部矛盾","内部矛盾"],"choices":[1],"tags":["第三章"]}
        ]}
    """.trimIndent()
    private val thirdReply = """
        {"format":2,"questions":[
          {"id":"1","type":"judge","prompt":"实践是检验真理的唯一标准","judge":true}
        ]}
    """.trimIndent()

    @Test fun `解析包裹结果并标记待确认`() {
        // 场景：AI 把 format=2 JSON 包在 ```json 代码块里，其中一道单选题缺答案，解析后两题都保留，缺答案的标为待确认
        val reply = "好的，以下是题目：\n```json\n" + """
            {"format":2,"questions":[
              {"id":"1","type":"single","prompt":"事物发展的根本原因在于","options":["外部矛盾","内部矛盾"],"choices":[1]},
              {"id":"2","type":"single","prompt":"两点论和重点论的统一是","options":["唯物论","辩证法","矛盾分析法","认识论"]}
            ]}
        """.trimIndent() + "\n```"
        val parsed = AiQuestionDraft.parseChunk(reply)
        assertEquals(listOf("事物发展的根本原因在于", "两点论和重点论的统一是"), parsed.drafts.map { it.question.prompt })
        assertEquals(listOf(false, true), parsed.drafts.map { it.pending })
        assertEquals(listOf("没找到答案，请补充"), parsed.drafts[1].problems)
    }

    @Test fun `单块失败不影响其它块`() = runTest {
        // 场景：三块资料中第 2 块 AI 回了一段道歉而不是 JSON，报「第 2 块识别失败」，第 1、3 块的题目照常保留并重新编号
        val replies = listOf(firstReply, "抱歉，这段内容我无法整理成题目。", thirdReply)
        var call = 0
        val result = AiQuestionDraft.generate(listOf("第一块", "第二块", "第三块")) { replies[call++] }
        assertEquals(listOf("第 2 块识别失败"), result.failures.map { it.message })
        assertEquals(listOf("事物发展的根本原因在于", "实践是检验真理的唯一标准"), result.drafts.map { it.question.prompt })
        assertEquals(listOf("q1", "q2"), result.drafts.map { it.question.id })
    }

    @Test fun `失败原因要写人话而不是异常类名`() = runTest {
        // 场景（issue #071）：密钥失效时 AI 接口报错，导入页只显示了「AiAccountException」；
        // 应显示接口错误的说明；AI 回了非 JSON 时也要说清楚是格式问题
        val replies = listOf<() -> String>({ throw cn.tonglu.app.data.ai.AiAccountException("密钥无效或没有这个模型的权限（invalid key）") },
            { "抱歉，这段内容我无法整理成题目。" })
        var call = 0
        val result = AiQuestionDraft.generate(listOf("第一块", "第二块")) { replies[call++]() }
        assertEquals(listOf("密钥无效或没有这个模型的权限（invalid key）", "AI 返回的内容不是题目格式"), result.failures.map { it.reason })
    }

    @Test fun `按段落分块`() {
        // 场景：12000 字的资料由 30 段、每段 400 字组成，按约 6000 字分块应得到 2 块，每块都在段落/句子结尾处断开
        val paragraph = "学而时习之不亦乐乎。".repeat(40)
        val text = List(30) { paragraph }.joinToString("\n\n")
        val chunks = AiQuestionDraft.chunk(text)
        assertEquals(listOf(6000, 6000), chunks.map { chunk -> chunk.count { !it.isWhitespace() } })
        assertEquals(listOf(true, true), chunks.map { it.endsWith("。") })
    }
}
