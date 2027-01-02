package cn.tonglu.app.data.coursebank

import org.junit.Assert.*
import org.junit.Test

class ReciteTest {
    private val concept = CourseConcept("c1", "遥感", "非接触探测")
    private val questions = listOf("甲", "乙", "甲").mapIndexed { i, chapter ->
        CourseQuestion("q$i", "short", "题$i", tags = listOf(chapter, "附加"))
    }
    private val ratings = mapOf("q0" to SelfRating.KNOWN, "q1" to SelfRating.UNKNOWN)
    private fun entries() = Recite.items(CourseBank(emptyList(), questions)).getValue(ReciteKind.Short)

    @Test fun `抽题范围只保留筛选后有答案的唯一题号`() {
        // 场景：已会、重复、空答案与全空格要点同时出现时，先筛未会再抽题，每道有效题只有一份。
        val cards = entries().map { it.copy(points = listOf("答案")) }
        val rows = cards + cards.last() + cards.first().copy(id = "空", points = listOf("  "))
        val sections = Recite.sections(rows, setOf("q2"), ratings, onlyMissed = true)
        assertEquals(listOf("q2", "q1"), Recite.pool(sections).map { it.id })
    }

    @Test fun `选择题判断题不进背诵`() {
        // 场景：没有概念的混合题库，打开背诵，只留下简答和论述。
        val bank = CourseBank(emptyList(), listOf("single", "multi", "judge", "blank", "short", "essay", "open")
            .map { CourseQuestion(it, it, "题干") })
        assertEquals(listOf("short", "essay", "open"), Recite.items(bank).values.flatten().map { it.id })
    }

    @Test fun `名词解释题和同名概念只留一条`() {
        // 场景：名词题与概念重名，保留概念原编号与定义，其他名词去掉题型前缀。
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("a", "short", "名词解释：遥感"),
            CourseQuestion("b", "short", "名词解释：电磁波"), CourseQuestion("c", "short", "解释名词: 波长")),
            concepts = listOf(concept))
        val items = Recite.items(bank).getValue(ReciteKind.Term)
        assertEquals(listOf("遥感", "电磁波", "波长"), items.map { it.prompt })
        assertEquals("c1", items.first().id)
        assertEquals(listOf("非接触探测"), items.first().points)
    }

    @Test fun `有概念时简答论述也在`() {
        // 场景：三种内容混排，按名词解释、简答、论述各出现一组。
        val bank = CourseBank(emptyList(), listOf(CourseQuestion("e", "essay", "论述"), questions.first()),
            concepts = listOf(concept))
        assertEquals(listOf(listOf("c1"), listOf("q0"), listOf("e")),
            Recite.items(bank).values.map { group -> group.map { it.id } })
    }

    @Test fun `题库更新后只给提炼的概念打标`() {
        // 场景：题库新增概念与本机重名，原库优先，剩下的本机概念标为 AI 整理。
        val bank = CourseBank(emptyList(), emptyList(), concepts = listOf(concept))
        val extra = listOf(CourseConcept("a", "遥感", "旧定义"), CourseConcept("b", "波长", "空间周期"))
        val items = Recite.items(bank, extra).getValue(ReciteKind.Term)
        assertEquals(listOf("c1", "b"), items.map { it.id })
        assertEquals(listOf(false, true), items.map { it.extracted })
    }

    @Test fun `同一章的条目归在一起`() {
        // 场景：甲乙甲交错，按首个标签分章，章节与章内条目均按首次出现排列。
        val groups = Recite.sections(entries())
        assertEquals(listOf("甲", "乙"), groups.map { it.title })
        assertEquals(listOf("q0", "q2"), groups.first().items.map { it.id })
    }

    @Test fun `没有章节的归到未分章节`() {
        // 场景：概念没有标签，打开列表时归到未分章节。
        val items = Recite.items(CourseBank(emptyList(), emptyList(), concepts = listOf(concept)))
        assertEquals("未分章节", Recite.sections(items.values.single()).single().title)
    }

    @Test fun `答案按圈码拆成要点`() {
        // 场景：参考答案用全角空格隔开圈码，按点提示时保留原编号。
        assertEquals(listOf("① 地面平台", "② 航空平台", "③ 航天平台"),
            Recite.points("① 地面平台　② 航空平台　③ 航天平台"))
    }

    @Test fun `拆不开的答案整条显示`() {
        // 场景：答案含公式但没有分点，整句保留。
        assertEquals(listOf("峰值 λmax ≈ 2898 / T。"), Recite.points("峰值 λmax ≈ 2898 / T。"))
    }

    @Test fun `括号序号和换行都分点`() {
        // 场景：参考答案同时有引言、括号和换行，保留引言与所有要点。
        assertEquals(listOf("如下", "（1）甲", "（2）乙", "丙"), Recite.points("如下\n（1）甲（2）乙\r\n丙"))
    }

    @Test fun `优先使用题库得分点`() {
        // 场景：同时有得分点和参考答案，直接使用原得分点。
        val q = questions.first().copy(reference = "其他", points = listOf("一", "二"))
        assertEquals(listOf("一", "二"), Recite.items(CourseBank(emptyList(), listOf(q))).values.single().single().points)
    }

    @Test fun `上次没背会的排最前且不重复`() {
        // 场景：上次不会一题、会了一题、未评一题，再背时不会的单列且原章不重复。
        val groups = Recite.sections(entries(), Recite.missed(ratings))
        assertEquals(listOf("上次没背会", "甲"), groups.map { it.title })
        assertEquals(listOf("q1", "q0", "q2"), groups.flatMap { it.items }.map { it.id })
    }

    @Test fun `只看没背会的包含没评过的`() {
        // 场景：只看没背会的，隐藏会了的题，显示不会和未评的题。
        val groups = Recite.sections(entries(), Recite.missed(ratings), ratings, onlyMissed = true)
        assertEquals(listOf("q1", "q2"), groups.flatMap { it.items }.map { it.id })
    }
}
