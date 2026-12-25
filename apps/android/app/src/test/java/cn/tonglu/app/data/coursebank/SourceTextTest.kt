package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceTextTest {
    private val source = "1、区域的基本属性有哪些？（3分）\n" +
        "（1）区域是地球表面的一部分（1分）\n" +
        "（2）区域具有一定的范围和界线（1分）\n" +
        "（3）区域具有一定的体系结构形式（1分）"

    @Test fun `答案丢了分值和换行时取回原文`() {
        // 场景：AI 丢了答案分点里的分值和换行，程序按原文取回完整片段（issue #184）
        val after = source.indexOf('\n')
        assertEquals("（1）区域是地球表面的一部分（1分）\n（2）区域具有一定的范围和界线（1分）",
            SourceText.restore(source, "（1）区域是地球表面的一部分（2）区域具有一定的范围和界线", after))
    }

    @Test fun `答案被改写几个字时换回原文`() {
        // 场景：AI 改写了答案中间几个字，用原文中相似度足够的片段替换回来（issue #184）
        val text = "1、区域有哪些特征？\n区域是地球表面的一部分，具有一定的范围与界线（3分）"
        val after = text.indexOf('\n')
        assertEquals("区域是地球表面的一部分，具有一定的范围与界线（3分）",
            SourceText.restore(text, "区域是地球表面的一部分，拥有一定的范围与界线", after))
    }

    @Test fun `答案是AI自己编的就标为对不上`() {
        // 场景：AI 给出的答案在原文里找不到相似片段，返回对不上且不改内容（issue #184）
        assertNull(SourceText.restore(source, "完全虚构的答案", source.indexOf('\n')))
    }

    @Test fun `同样的答案出现两次时取题干后面最近的`() {
        // 场景：同一句答案在原文出现两次，取题干位置之后最近的一处（issue #184）
        val text = "1、甲题干\n共同答案\n2、乙题干\n共同答案（2分）"
        assertEquals("共同答案（2分）", SourceText.restore(text, "共同答案", text.indexOf("2、乙题干")))
    }

    @Test fun `还原不会把下一道题带进来`() {
        // 场景：相似片段延伸进下一道题的题号行，整段放弃而不是把下一题带进答案（issue #184）
        val text = "1、甲题干\n标准答案是区域具有整体性\n2、区域的基本属性有哪些？\n3、丙题干\n答案丙"
        assertNull(SourceText.restore(text, "标准答案是区域具有整体性区域的基本属性有哪些", text.indexOf('\n') + 1))
    }

    @Test fun `填空题干有一段不在原文就标为对不上`() {
        // 场景：填空题干按 ____ 切开后有一段在原文找不到，题干标为对不上且不替换（issue #184）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "blank", "一半是____，大部分是____",
            blanks = listOf(listOf("1/2"), listOf("0.5")))))
        val review = SourceText.review(bank, "1、一半是1/2，另一半是0.5")
        assertEquals("题干和原文对不上", review.doubts["q1"]?.reason)
        assertEquals("一半是____，大部分是____", review.bank.questions.single().prompt)
    }

    @Test fun `选择题干还原后不带答案括号`() {
        // 场景：原文题干末尾带选择题答案括号，还原后的题干保留分值但不带答案（issue #184）
        val text = "1、区域的基本属性有哪些？（A）（3分）\nA.甲\nB.乙\n答案：A"
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "single", "区域的基本属性有哪些（A）",
            options = listOf("甲", "乙"), choices = listOf(0))))
        val review = SourceText.review(bank, text)
        assertEquals("区域的基本属性有哪些？（3分）", review.bank.questions.single().prompt)
    }

    @Test fun `原文没有的解析会删掉`() {
        // 场景：AI 自行补了原文没有的解析，核对后把解析删掉（issue #184）
        val text = "1、区域的基本属性有哪些？\n（1）区域是地球表面的一部分"
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "区域的基本属性有哪些",
            reference = "区域是地球表面的一部分", explanation = "原文没有这段解析")))
        val review = SourceText.review(bank, text)
        assertNull(review.bank.questions.single().explanation)
    }

    @Test fun `得分点不在答案里就清空`() {
        // 场景：AI 列的得分点有一条不在还原后的参考答案里，整组得分点清空（issue #184）
        val text = "1、区域的基本属性有哪些？\n（1）区域具有整体性\n（2）区域具有差异性"
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "区域的基本属性有哪些",
            reference = "区域具有整体性\n区域具有差异性", points = listOf("区域具有整体性", "原文没有的分点"))))
        val review = SourceText.review(bank, text)
        assertEquals(emptyList<String>(), review.bank.questions.single().points)
    }

    @Test fun `没有参考答案时按原文还原得分点`() {
        // 场景：AI 只给了得分点没给参考答案，每条得分点仍按原文还原（issue #184）
        val text = "1、区域的基本属性有哪些？\n区域具有整体性\n区域具有差异性"
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "区域的基本属性有哪些",
            points = listOf("区域具有整体性", "区域具有差异性"))))
        val review = SourceText.review(bank, text)
        assertNull(review.bank.questions.single().reference)
        assertEquals(listOf("区域具有整体性", "区域具有差异性"), review.bank.questions.single().points)
        assertNull(review.doubts["q1"])
    }

    @Test fun `题目还原后含公式或图片标记标为对不上`() {
        // 场景：Word 的公式位置原样留下标记，还原后的题干仍含标记时进入待确认（issue #184）
        val text = "1、求值【公式】\n结果【公式】"
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "求值【公式】",
            reference = "结果【公式】")))
        val review = SourceText.review(bank, text)
        assertEquals("原文有公式或图片没读出来", review.doubts["q1"]?.reason)
        assertEquals("求值【公式】", review.bank.questions.single().prompt)
    }

    @Test fun `AI漏掉的公式图片标记按原文补回并标为对不上`() {
        // 场景：AI 输出时漏掉了原文开头的公式和图片标记，还原时从原文补回并进入待确认（issue #184）
        val text = "1、【公式】求值\n【图片】结果"
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "求值", reference = "结果")))
        val review = SourceText.review(bank, text)
        assertEquals("原文有公式或图片没读出来", review.doubts["q1"]?.reason)
        assertEquals("【公式】求值", review.bank.questions.single().prompt)
        assertEquals("【图片】结果", review.bank.questions.single().reference)
    }

    @Test fun `出题顺序和原文不同也能找到`() {
        // 场景：AI 先出后面的题再出前面的，答案都在原文里，不能误报对不上（issue #184）
        val text = "1、甲题有哪些特征\n甲的完整答案内容（2分）\n2、乙题有哪些特征\n乙的完整答案内容（2分）"
        val bank = CourseBank(emptyList(), listOf(
            CourseQuestion("q1", "short", "乙题有哪些特征", reference = "乙的完整答案内容"),
            CourseQuestion("q2", "short", "甲题有哪些特征", reference = "甲的完整答案内容")))
        val review = SourceText.review(bank, text)
        assertEquals(emptyMap<String, Doubt>(), review.doubts)
        assertEquals("甲的完整答案内容（2分）", review.bank.questions[1].reference)
    }

    @Test fun `填空的答案不在原文就标为对不上`() {
        // 场景：填空题干在原文，空里的答案是 AI 自己填的（issue #184）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "blank", "城市的本质特征是____",
            blanks = listOf(listOf("集聚")))))
        assertEquals("答案和原文对不上", SourceText.review(bank, "1、城市的本质特征是______").doubts["q1"]?.reason)
    }

    @Test fun `只有符号的选项不算对不上`() {
        // 场景：选项是「＞」「＜」这类符号，没有字可比（issue #184）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "single", "甲和乙的大小关系是",
            options = listOf("＞", "＜"), choices = listOf(0))))
        assertEquals(emptyMap<String, Doubt>(), SourceText.review(bank, "1、甲和乙的大小关系是\nA.＞ B.＜").doubts)
    }

    @Test fun `换回原文时不丢百分号减号和括号`() {
        // 场景：选项开头结尾是「[」「-」「%」，这些符号不参与比对，但换回来时一个也不能少（issue #184）
        val text = "1、莫兰指数的取值范围是（ ）\nA.[0, 1] B.[-1, 1]\nC.−5% D.(P₁ + P₂) / P₃\n2、答案：约占 39.68%"
        for (option in listOf("[0, 1]", "[-1, 1]", "−5%", "(P₁ + P₂) / P₃", "约占 39.68%"))
            assertEquals(option, SourceText.restore(text, option))
        assertEquals("莫兰指数的取值范围是（ ）", SourceText.restore(text, "莫兰指数的取值范围是（ ）"))
    }

    @Test fun `原文词中间断开的空格不带回来`() {
        // 场景：原文从 PDF 转来，「资源」断成「资 源」，分值照取，断开的空格不要（issue #184）
        assertEquals("没有必要的自然资源，决不可能出现某种活动。（1分）",
            SourceText.restore("没有必要的自然资 源，决不可能出现 某种活动。（1分）", "没有必要的自然资源，决不可能出现某种活动。"))
    }

    @Test fun `背诵卡的题干不改`() {
        // 场景：名词解释的题干是「名词解释：词条」，原文写成问句，题干保持不变（issue #184）
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("q1", "short", "名词解释：都市区", reference = "中心市与外围县")))
        assertEquals("名词解释：都市区", SourceText.review(bank, "1. 都市区？\n中心市与外围县").bank.questions.single().prompt)
    }
}
