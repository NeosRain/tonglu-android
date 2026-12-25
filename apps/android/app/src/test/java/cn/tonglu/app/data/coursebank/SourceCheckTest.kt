package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceCheckTest {
    @Test fun 只列前五题并保留总数() {
        // 场景：简答题全漏，其他题型的富余题不能抵扣，只列前五题（issue #169）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "essay", "其他")))
        assertEquals("可能漏了 19 题：简答题第 1 题「问题1」、第 2 题「问题2」、第 3 题「问题3」、第 4 题「问题4」、第 5 题「问题5」",
            SourceCheck.notice(listOf(source), bank))
    }

    @Test fun 跨段延续大题遇到新文件停止() {
        // 场景：计算题跨段，第二段的题仍要追问，新文件和填空题不核对（issue #169）
        val sections = SourceCheck.sections(listOf("一、计算题\n1. 甲", "2. 乙\n二、填空题\n3. 丙\n=== 文件：新 ===\n4. 丁"))
        assertEquals(listOf("乙"), sections.last().map { it.prompt })
    }

    private val source = "二、简答题（共19题）\n" + (1..19).joinToString("\n") { "$it. 问题$it" }

    @Test fun 说出缺哪几题() {
        // 场景：19 题识别 17 题，提示原题号和题干（issue #169）
        val questions = (1..19).filterNot { it == 8 || it == 14 }.map { CourseQuestion("$it", "short", "问题$it") }
        assertEquals("可能漏了 2 题：简答题第 8 题「问题8」、第 14 题「问题14」",
            SourceCheck.notice(listOf(source), CourseBank(emptyList(), questions)))
    }

    @Test fun 改写题干不算漏() {
        // 场景：同型题改写了题干，未匹配的结果抵掉原题（issue #169）
        val q = CourseQuestion("1", "short", "什么是都市区？")
        assertEquals(null, SourceCheck.notice(listOf("简答题\n1. 都市区"), CourseBank(emptyList(), listOf(q))))
    }

    @Test fun 两个版本只算一次() {
        // 场景：空白版和答案版题号、括注不同，选择题不参与核对（issue #169）
        assertEquals("可能漏了 1 题：论述题第 1 题「城市化」", SourceCheck.notice(
            listOf("三、论述题\n1. 城市化\n四、选择题\n2. 人口", "论述题\n3、城市化（10分）"), CourseBank(emptyList(), emptyList())))
    }

    @Test fun 答案分点不当成题() {
        // 场景：答案分点从 1 开始，随后恢复原题号，忽略中间分点（issue #169）
        val text = "简答题\n1. 甲\n2. 乙\n参考答案：\n1. 要点一\n2. 要点二\n3. 要点三\n3. 丙"
        assertEquals("可能漏了 3 题：简答题第 1 题「甲」、第 2 题「乙」、第 3 题「丙」",
            SourceCheck.notice(listOf(text), CourseBank(emptyList(), emptyList())))
    }

    private fun prompts(vararg parts: String) = SourceCheck.sections(parts.toList()).flatten().map { it.prompt }

    @Test fun 分点数到下一题题号也不混() {
        // 场景：第 2 题答案有 5 个分点，第 3 题答案有 3 个分点，最后一题答案有 4 个分点（issue #169）
        assertEquals(listOf("甲", "乙", "丙", "丁"), prompts("简答题\n1. 甲\n2. 乙\n1. a\n2. b\n3. c\n4. d\n5. e\n" +
            "3. 丙\n1. a\n2. b\n3. c\n4. 丁\n1. a\n2. b\n3. c\n4. d"))
        assertEquals(listOf("甲", "乙", "丙", "丁"), prompts("简答题\n1. 甲\n2. 乙\n1. a\n2. b\n3. 丙\n1. a\n2. b\n3. c\n4. 丁\n1. a"))
    }

    @Test fun 分几页写标题题号接着排() {
        // 场景：同一大题每页重写一次标题，第 2 题的分点在翻页前，下一页从第 3 题开始（issue #169）
        assertEquals(listOf("甲", "乙", "丙"), prompts("三、简答题\n1、甲\n2、乙\n1. a\n2. b\n3. c", "三、简答题\n3、丙"))
    }

    @Test fun 带括号的编号是分点() {
        // 场景：题号写「1、」，答案从「（3）」才单独成行，不当成第 3 题（issue #169）
        assertEquals(listOf("甲", "乙"), prompts("论述题\n1、甲\n2、乙\n目标性（1）；动态性（2）\n（3）决策\n（4）队伍"))
        assertEquals(listOf("甲", "乙"), prompts("论述题\n（1）甲\n1. a\n2. b\n（2）乙"))
    }

    @Test fun 名词解释只取词条() {
        // 场景：背诵版把释义写在词条后面，和空白版的同一个词算一题，题库里有就不报（issue #169）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q", "short", "名词解释：地理加权回归")))
        assertEquals(null, SourceCheck.notice(listOf("一、名词解释\n1．地理加权回归",
            "一、名词解释（26 题）\n1．地理加权回归（GWR）：传统线性回归的局部扩展。"), bank))
    }

    @Test fun `没有题号的材料分析题漏掉时要提示`() {
        // 场景：材料分析题有材料却没有题号，整段也没转出任何题目，提示这部分漏了（issue #184）
        val text = "三、材料分析题\n阅读材料：区域是地球表面的一部分。\n问题：区域有哪些基本属性？"
        assertEquals("「材料分析题」这部分没有转出题目", SourceCheck.notice(listOf(text), CourseBank(emptyList(), emptyList())))
    }

    @Test fun `大题有题目转出时不提示`() {
        // 场景：材料分析题转出了出自该段材料的题目，不再提示整块漏题（issue #184）
        val text = "三、材料分析题\n阅读材料：区域是地球表面的一部分。\n问题：区域有哪些基本属性？"
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "区域有哪些基本属性",
            reference = "区域是地球表面的一部分")))
        assertEquals(null, SourceCheck.notice(listOf(text), bank))
    }

    @Test fun `材料分析只有带编号的步骤也算漏题`() {
        // 场景：材料分析题没有题干，只有编号的答题步骤，AI 整块跳过了（issue #184）
        val text = "三、材料分析题\n1、先判断区域类型并说明理由\n2、再列出发展条件和限制因素"
        assertEquals("「材料分析题」这部分没有转出题目", SourceCheck.notice(listOf(text), CourseBank(emptyList(), emptyList())))
    }

    @Test fun `只有选项字母的答案页不算漏题`() {
        // 场景：文件末尾单独一页「单选题」只列了每题选什么（issue #184）
        val text = "单选题\n1.A 2.B 3.C\n判断题\n1.√ 2.×"
        assertEquals(null, SourceCheck.notice(listOf(text), CourseBank(emptyList(), emptyList())))
    }
}
