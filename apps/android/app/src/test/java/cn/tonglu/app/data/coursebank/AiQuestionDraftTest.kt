package cn.tonglu.app.data.coursebank

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AiQuestionDraftTest {
    @Test fun 漏列的题再问一次() = runTest {
        // 场景：目录漏两题，带题干追问补回，最终无提示（issue #169）
        val source = "简答题\n1. 甲\n2. 乙\n3. 丙"
        val result = AiQuestionDraft.generate(listOf(source)) { message ->
            val task = message.substringAfter("任务：")
            when {
                "整理目录" in task -> """{"format":2,"outline":[{"n":1,"head":"甲"}]}"""
                "outline" in task && "乙" in task && "丙" in task ->
                    """{"format":2,"outline":[{"n":2,"head":"乙"},{"n":3,"head":"丙"}]}"""
                "丙" in task -> """{"format":2,"questions":[{"id":"1","type":"short","prompt":"甲"},{"id":"2","type":"short","prompt":"乙"},{"id":"3","type":"short","prompt":"丙"}]}"""
                else -> """{"format":2,"questions":[{"id":"1","type":"short","prompt":"甲"}]}"""
            }
        }
        val questions = result.drafts.map { it.question }
        assertEquals(listOf("甲", "乙", "丙"), questions.map { it.prompt })
        assertEquals(emptyList<DraftFailure>(), result.failures)
        assertEquals(null, SourceCheck.notice(listOf(source), CourseBank(emptyList(), questions)))
    }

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

    @Test fun 转题进度只增不减() = runTest {
        // 场景：出题漏了一道，补问前不提前到顶，补齐才完成（issue #112）
        val values = mutableListOf<Int>()
        AiQuestionDraft.generate(listOf("资料"), onPercent = { values += it }) { message ->
            when {
                "整理目录" in message -> outline(3)
                "上次漏了" in message -> page(3..3)
                else -> page(1..2)
            }
        }
        assertEquals(listOf(50, 66, 100), values)
    }

    @Test fun 续目录发现更多批次时保留已显示的进度() = runTest {
        // 场景：续目录后请求总数从三增到七，第二次响应不能把进度从 33% 降到 28%（issue #112）
        val values = mutableListOf<Int>()
        val replies = ArrayDeque(listOf(
            outline(1).dropLast(1) + ""","done":false}""", outline(121, start = 2),
            page(1..30), page(31..60), page(61..90), page(91..120), page(121..121),
        ))
        AiQuestionDraft.generate(listOf("资料"), onPercent = { values += it }) { replies.removeFirst() }
        assertEquals(listOf(33, 42, 57, 71, 85, 100), values)
    }

    private fun outline(end: Int, start: Int = 1) = (start..end).joinToString(",",
        """{"format":2,"outline":[""", "]}") { """{"n":$it,"head":"题干$it"}""" }

    private fun page(range: IntRange) = range.joinToString(",", """{"format":2,"questions":[""", "]}") {
        """{"type":"judge","prompt":"题干$it","judge":true}"""
    }

    @Test fun `每次请求都带全部文件全文且全文在任务行之前`() = runTest {
        // 场景：空白和答案分两个长文件，整理目录和出题都先发全文再发任务（issue #080）
        val a = "=== 文件：练习.txt ===\n" + "题".repeat(6100)
        val b = "=== 文件：答案.txt ===\n答：（1）甲（2）乙"
        val messages = mutableListOf<String>()
        AiQuestionDraft.generate(listOf(a, b)) {
            messages += it
            if ("整理目录" in it) outline(1) else page(1..1)
        }
        assertEquals(true, messages.all { it.substringBeforeLast("\n\n任务：") == "$a\n\n$b" })
        assertEquals(true, messages.first().substringAfterLast('\n').contains("整理目录"))
        assertEquals(true, messages.last().substringAfterLast('\n').contains("只输出目录第 1–1 题"))
    }

    @Test fun `目录341题时分12次出题每次30题`() = runTest {
        // 场景：长目录按题号分页，末页只取剩余题目且带上对应题头（issue #080）
        val tasks = mutableListOf<String>()
        val result = AiQuestionDraft.generate(listOf("资料")) { message ->
            if ("整理目录" in message) outline(341) else {
                val task = message.substringAfterLast('\n')
                val match = Regex("""只输出目录第 (\d+)–(\d+) 题""").find(task)!!
                tasks += match.value
                val (a, b) = match.destructured
                assertEquals(true, "题干$a" in task && "题干$b" in task)
                page(a.toInt()..b.toInt())
            }
        }
        assertEquals(listOf("1–30", "31–60", "61–90", "91–120", "121–150", "151–180", "181–210", "211–240",
            "241–270", "271–300", "301–330", "331–341").map { "只输出目录第 $it 题" }, tasks)
        assertEquals(341, result.drafts.size)
    }

    @Test fun `目录被截断时继续要目录`() = runTest {
        // 场景：第二条题头在字符串中截断，只保留完整项，从第 2 题接续（issue #080）
        val tasks = mutableListOf<String>()
        val result = AiQuestionDraft.generate(listOf("资料")) {
            tasks += it.substringAfterLast('\n')
            when (tasks.size) {
                1 -> """{"format":2,"outline":[{"n":1,"head":"题干1"},{"n":2,"head":"题"""
                2 -> outline(2, 2)
                else -> page(1..2)
            }
        }
        assertEquals(true, "从第 2 题起继续目录" in tasks[1])
        assertEquals(true, "题干1" in tasks.last() && "题干2" in tasks.last())
        assertEquals(listOf("题干1", "题干2"), result.drafts.map { it.question.prompt })
    }

    @Test fun `某页失败其余页照常`() = runTest {
        // 场景：第 2 页网络中断，只记录一次失败，第 1 和第 3 页照常编号（issue #080）
        val result = AiQuestionDraft.generate(listOf("资料")) {
            when {
                "整理目录" in it -> outline(61)
                "1–30 " in it -> page(1..30)
                "31–60 " in it -> throw java.io.IOException()
                else -> page(61..61)
            }
        }
        assertEquals(listOf("连不上 AI 接口，检查网络后重试"), result.failures.map { it.reason })
        assertEquals(31, result.drafts.size)
        assertEquals("题干61", result.drafts.last().question.prompt)
        assertEquals("q31", result.drafts.last().question.id)
    }

    @Test fun `失败原因要写人话而不是异常类名`() = runTest {
        // 场景：接口拒绝与非 JSON 出题响应，分别展示原文与格式原因（issue #071）
        val result = AiQuestionDraft.generate(listOf("资料")) {
            when {
                "整理目录" in it -> outline(31)
                "1–30 " in it -> throw cn.tonglu.app.data.ai.AiAccountException("密钥无效或没有这个模型的权限（invalid key）")
                else -> "抱歉，这段内容我无法整理成题目。"
            }
        }
        assertEquals(listOf("密钥无效或没有这个模型的权限（invalid key）", "AI 返回的内容不是题目格式"), result.failures.map { it.reason })
    }

    @Test fun `概念进concepts不进题目`() = runTest {
        // 场景：背诵版两条概念与一道题同课，概念仅保存在闪卡数据里（issue #082）
        val result = AiQuestionDraft.generate(listOf("资料")) {
            if ("整理目录" in it) """{"format":2,"outline":[{"n":1,"head":"题干1"}],"concepts":[
                {"term":"遥感","definition":"非接触探测"},{"term":"平台","definition":"运载工具"}]}"""
            else page(1..1)
        }
        assertEquals(listOf(CourseConcept("c1", "遥感", "非接触探测"), CourseConcept("c2", "平台", "运载工具")), result.concepts)
        assertEquals(listOf("题干1"), result.drafts.map { it.question.prompt })
    }

    @Test fun `下载保留概念编号和标签`() {
        // 场景：下载发布的题库，闪卡仍用原编号与解释（issue #082）
        val parsed = AiQuestionDraft.parseChunk("""{"format":2,"questions":[{"type":"judge","prompt":"甲","judge":true}],
            "concepts":[{"id":"c7","term":"遥感","definition":"非接触探测","tags":["绪论"]}]}""")
        assertEquals(listOf(CourseConcept("c7", "遥感", "非接触探测", listOf("绪论"))), parsed.concepts)
    }

    @Test fun `目录明确未完时保留已有概念并继续`() = runTest {
        // 场景：目录完整但 done 为 false，接续后按实际总题数显示进度，不重复累计概念（issue #080）
        val progress = mutableListOf<String>()
        val result = AiQuestionDraft.generate(listOf("资料"), { progress += it }) {
            when {
                "整理目录" in it -> """{"format":2,"outline":[{"n":1,"head":"甲"}],"concepts":[{"term":"遥感","definition":"探测"}],"done":false}"""
                "从第 2 题起" in it -> """{"format":2,"outline":[{"n":2,"head":"乙"}],"concepts":[{"term":"遥感","definition":"探测"}],"done":true}"""
                else -> page(1..2)
            }
        }
        assertEquals(listOf("AI 正在整理目录", "AI 正在出第 1–2 题 / 共 2 题"), progress)
        assertEquals(listOf(CourseConcept("c1", "遥感", "探测")), result.concepts)
    }

    @Test fun `出题页少回题目时保留已识别题并提示缺题`() = runTest {
        // 场景：AI 返回合法 JSON 却少了一题，再要一次仍没有，保留识别结果并给缺的题留一张待补题（issue #080 #107）
        val result = AiQuestionDraft.generate(listOf("资料")) {
            if ("整理目录" in it) outline(2) else page(1..1)
        }
        assertEquals(listOf("题干1", "题干1", "题干2"), result.drafts.map { it.question.prompt })
        assertEquals(listOf(false, false, true), result.drafts.map { it.pending })
        assertEquals(listOf("第 2 题「题干2」没识别出来"), result.failures.map { it.message })
    }

    @Test fun `一批输出被截断时拆成两半重出不丢题`() = runTest {
        // 场景：第 31–60 题答案很长，30 题一批的回复超长被截断成半截 JSON；拆成 15 题一批后都能完整返回，60 题一题不少且没有失败（issue #083）
        val tasks = mutableListOf<String>()
        val result = AiQuestionDraft.generate(listOf("资料")) { message ->
            if ("整理目录" in message) outline(60) else {
                val (a, b) = Regex("""只输出目录第 (\d+)–(\d+) 题""").find(message.substringAfterLast('\n'))!!.destructured
                tasks += "$a–$b"
                val full = page(a.toInt()..b.toInt())
                if (a.toInt() >= 31 && b.toInt() - a.toInt() + 1 > 15) full.take(full.length / 2) else full
            }
        }
        assertEquals(listOf("1–30", "31–60", "31–45", "46–60"), tasks)
        assertEquals(60, result.drafts.size)
        assertEquals((1..60).map { "题干$it" }, result.drafts.map { it.question.prompt })
        assertEquals(emptyList<DraftFailure>(), result.failures)
    }

    @Test fun `拆到单题仍截断才记失败`() = runTest {
        // 场景：第 2 题本身就超长，怎么拆都截断；只丢这一题并写明原因，其他题保留（issue #083）
        val result = AiQuestionDraft.generate(listOf("资料")) { message ->
            if ("整理目录" in message) outline(4) else {
                val (a, b) = Regex("""只输出目录第 (\d+)–(\d+) 题""").find(message.substringAfterLast('\n'))!!.destructured
                val full = page(a.toInt()..b.toInt())
                if (2 in a.toInt()..b.toInt()) full.dropLast(5) else full
            }
        }
        assertEquals(listOf("题干1", "题干2", "题干3", "题干4"), result.drafts.map { it.question.prompt })
        assertEquals(listOf(false, true, false, false), result.drafts.map { it.pending })
        assertEquals(listOf("第 2 题「题干2」没识别出来"), result.failures.map { it.message })
        assertEquals("AI 输出太长被截断，这题请手动补", result.failures.single().reason)
    }

    @Test fun `批内一题转义非法时拆开只丢这一题`() = runTest {
        // 场景：计量地理学第 2 题公式里少了一个引号，整页 JSON 外形完整却解析失败；拆开后只丢这一题，原因写格式不对（issue #085）
        val result = AiQuestionDraft.generate(listOf("资料")) { message ->
            if ("整理目录" in message) outline(4) else {
                val (a, b) = Regex("""只输出目录第 (\d+)–(\d+) 题""").find(message.substringAfterLast('\n'))!!.destructured
                page(a.toInt()..b.toInt()).replace("\"题干2\"", "题干2\"")
            }
        }
        assertEquals(listOf("题干1", "题干2", "题干3", "题干4"), result.drafts.map { it.question.prompt })
        assertEquals(listOf(false, true, false, false), result.drafts.map { it.pending })
        assertEquals(listOf("第 2 题「题干2」没识别出来"), result.failures.map { it.message })
        assertEquals("AI 返回的内容不是题目格式", result.failures.single().reason)
    }

    @Test fun `批内校验不过也拆开只丢坏题`() = runTest {
        // 场景：区域分析第 31–60 题整页回复 JSON 合法但某题缺题干、或回复前带一句说明，校验不过；拆开后只丢那一题（issue #096）
        val result = AiQuestionDraft.generate(listOf("资料")) { message ->
            if ("整理目录" in message) outline(4) else {
                val (a, b) = Regex("""只输出目录第 (\d+)–(\d+) 题""").find(message.substringAfterLast('\n'))!!.destructured
                val range = a.toInt()..b.toInt()
                if (3 in range) "好的，以下是题目：" + page(range).replace("\"format\":2", "\"format\":1") else page(range)
            }
        }
        assertEquals(listOf("题干1", "题干2", "题干3", "题干4"), result.drafts.map { it.question.prompt })
        assertEquals(listOf(false, false, true, false), result.drafts.map { it.pending })
        assertEquals(listOf("第 3 题「题干3」没识别出来"), result.failures.map { it.message })
        assertEquals("AI 返回的内容不是题目格式", result.failures.single().reason)
    }

    @Test fun `长资料分段列目录不会只列开头几题`() = runTest {
        // 场景：遥感概论三份资料八万字四百多题，AI 每次最多肯列 60 题就说完了；分段并追问后 400 题一道不少（issue #106）
        val file = (1..400).joinToString("\n", "=== 文件：汇总.docx ===\n") { "$it. 遥感题目编号$it 下列说法正确的是" + "选项".repeat(80) }
        val listed = mutableMapOf<String, Int>()
        val result = AiQuestionDraft.generate(listOf(file)) { message ->
            val task = message.substringAfter("\n\n任务：")
            if ("outline" in task) {
                val (from, to) = Regex("""从「.*?编号(\d+) .*?到「.*?编号(\d+) """).find(task.replace("=== 文件：汇总.docx ===", "编号1 "))!!.destructured
                val done = listed[from] ?: 0
                val rest = ((from.toInt() + done)..to.toInt()).take(60)
                listed[from] = done + rest.size
                rest.withIndex().joinToString(",", """{"format":2,"outline":[""", """],"done":true}""") { (i, n) ->
                    """{"n":${done + i + 1},"head":"遥感题目编号$n 下列"}"""
                }
            } else Regex("""遥感题目编号(\d+) """).findAll(task.substringAfter("题头：")).map { it.groupValues[1] }
                .joinToString(",", """{"format":2,"questions":[""", "]}") { """{"type":"judge","prompt":"遥感题目编号$it 下列说法正确的是","judge":true}""" }
        }
        assertEquals((1..400).toList(), result.drafts.map { Regex("""编号(\d+)""").find(it.question.prompt)!!.groupValues[1].toInt() })
        assertEquals(emptyList<DraftFailure>(), result.failures)
    }

    @Test fun `追问目录时又把旧题重列一遍不会变成新题`() = runTest {
        // 场景：长资料追问「还有没有」，AI 从头重列且题头长短不一，每道题仍只算一次、只出一次（issue #169）
        val file = (1..60).joinToString("\n", "=== 文件：答案.docx ===\n") { "$it. 第${it}种地理数据的来源和分类方法是什么？" + "解答".repeat(120) }
        var pages = 0
        val result = AiQuestionDraft.generate(listOf(file)) { message ->
            val task = message.substringAfter("\n\n任务：")
            if ("outline" in task) {
                val from = Regex("""从第 (\d+) 题起""").find(task)?.groupValues?.get(1)?.toInt() ?: 1
                val part = Regex("""第 (\d)/""").find(task)!!.groupValues[1].toInt()
                val numbers = if (part == 1) 1..5 else 6..10
                numbers.withIndex().joinToString(",", """{"format":2,"outline":[""", """],"done":true}""") { (i, n) ->
                    """{"n":${from + i},"head":"第${n}种地理数据的来源和分类方法${if (from > 1) "是什么？" else ""}"}"""
                }
            } else {
                pages++
                Regex("""第(\d+)种地理数据""").findAll(task.substringAfter("题头：")).map { it.groupValues[1] }
                    .joinToString(",", """{"format":2,"questions":[""", "]}") { """{"type":"judge","prompt":"第${it}种地理数据的来源和分类方法是什么？","judge":true}""" }
            }
        }
        assertEquals((1..5).toList(), result.drafts.take(5).map { Regex("""第(\d+)种""").find(it.question.prompt)!!.groupValues[1].toInt() })
        assertEquals(result.drafts.size, result.drafts.distinctBy { it.question.prompt }.size)
        assertEquals(emptyList<DraftFailure>(), result.failures)
    }

    @Test fun `每一段都把整份题库重列一遍时每题仍只出一次`() = runTest {
        // 场景：资料分两段，AI 处理每段都列出全部题；其中两道题开头相同，两道都要保留（issue #169）
        val heads = listOf("下列关于空间数据结构的说法正确的一项是", "下列关于空间数据结构的说法错误的一项是", "简述地理数据的来源和分类方法")
        val file = "=== 文件：题库.docx ===\n" + heads.mapIndexed { i, h -> "${i + 1}. $h" + "资料".repeat(4600) }.joinToString("\n")
        val result = AiQuestionDraft.generate(listOf(file)) { message ->
            val task = message.substringAfter("\n\n任务：")
            if ("outline" in task) {
                if (Regex("""从第 \d+ 题起""").containsMatchIn(task)) """{"format":2,"outline":[],"done":true}"""
                else """{"format":2,"outline":[{"n":1,"head":"下列关于空间数据结构的说法"},{"n":2,"head":"下列关于空间数据结构的说法"},{"n":3,"head":"简述地理数据的来源和分类方法"}],"done":true}"""
            } else heads.joinToString(",", """{"format":2,"questions":[""", "]}") { """{"type":"judge","prompt":"$it","judge":true}""" }
        }
        assertEquals(3, result.drafts.size)
        assertEquals(heads, result.drafts.map { it.question.prompt })
    }

    @Test fun `出题时附带没编号的概念不影响题目`() {
        // 场景：AI 出题时顺手附上名词解释，但没写编号，题目照常识别（issue #169）
        val parsed = AiQuestionDraft.parseChunk("""{"format":2,"concepts":[{"term":"地理探测器","definition":"探测空间分异性的方法"}],"questions":[{"type":"judge","prompt":"地球是圆的","judge":true}]}""")
        assertEquals(listOf("地球是圆的"), parsed.drafts.map { it.question.prompt })
        assertEquals(listOf("地理探测器"), parsed.concepts.map { it.term })
    }

    @Test fun `少给的题只把缺的再要一次`() = runTest {
        // 场景：计量地理学第 121–123 题只返回 1 题，追问缺的两题后补齐，没有失败提示（issue #107）
        val tasks = mutableListOf<String>()
        val result = AiQuestionDraft.generate(listOf("资料")) { message ->
            val task = message.substringAfterLast('\n')
            when {
                "整理目录" in task -> outline(3)
                "上次漏了" in task -> { tasks += task.substringAfter("题头："); page(2..3) }
                else -> page(1..1)
            }
        }
        assertEquals(listOf("题干1", "题干2", "题干3"), result.drafts.map { it.question.prompt })
        assertEquals(1, tasks.size)
        assertEquals(false, "题干1" in tasks.single())
        assertEquals(emptyList<DraftFailure>(), result.failures)
    }

    @Test fun `公式里没转义的反斜杠不算格式错`() {
        // 场景：答案里写了 \lambda 和 \upsilon，反斜杠没转义，题目照样能读出来（issue #107）
        val parsed = AiQuestionDraft.parseChunk("""{"format":2,"questions":[{"type":"short","prompt":"波长公式","reference":"c=\lambda\upsilon，第一行\n第二行"}]}""")
        assertEquals("c=\\lambda\\upsilon，第一行\n第二行", parsed.drafts.single().question.reference)
    }
}
