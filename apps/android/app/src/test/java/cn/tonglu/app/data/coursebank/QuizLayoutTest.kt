package cn.tonglu.app.data.coursebank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** issue #173：计算题、简答题的排版。例子都取自真实题库。 */
class QuizLayoutTest {
    private fun table(text: String) = promptBlocks(text).filterIsInstance<QuizBlock.Table>().single()
    private fun plain(nodes: List<MathNode>): String = nodes.joinToString("") {
        when (it) {
            is MathNode.Plain -> it.text
            is MathNode.Power -> "^${it.text}"
            is MathNode.Fraction -> "{${plain(it.top)}|${plain(it.bottom)}}"
        }
    }

    @Test fun `带标签的方括号数据排成表格`() {
        // 场景：熵权法题干里四项指标各带一组比重，应成一张 4 行 3 列的表，前后文字保留
        val blocks = promptBlocks("某综合评价包含3个评价对象、4项指标，各指标下3个对象的比重（列和为1）分别为：指标1[0.60,0.30,0.10]、指标2[0.40,0.35,0.25]、指标3[0.34,0.33,0.33]、指标4[0.50,0.20,0.30]。请用熵权法计算各指标的信息熵与权重。")
        assertEquals(QuizBlock.Paragraph("某综合评价包含3个评价对象、4项指标，各指标下3个对象的比重（列和为1）分别为："), blocks[0])
        assertEquals(QuizBlock.Table(listOf("", "对象1", "对象2", "对象3"), listOf(
            listOf("指标1", "0.60", "0.30", "0.10"), listOf("指标2", "0.40", "0.35", "0.25"),
            listOf("指标3", "0.34", "0.33", "0.33"), listOf("指标4", "0.50", "0.20", "0.30"))), blocks[1])
        assertEquals(QuizBlock.Paragraph("请用熵权法计算各指标的信息熵与权重。"), blocks[2])
    }

    @Test fun `转移概率矩阵的列名和行名一致`() {
        // 场景：耕地→[…] 这种方阵，表头要写明从哪类到哪类
        val table = table("其状态转移概率矩阵为：耕地→[0.80,0.15,0.05]，建设用地→[0.10,0.70,0.20]，林地→[0.05,0.25,0.70]。已知初期")
        assertEquals(listOf("从 \\ 到", "耕地", "建设用地", "林地"), table.header)
        assertEquals(listOf("建设用地", "0.10", "0.70", "0.20"), table.rows[1])
    }

    @Test fun `嵌套矩阵排成表格`() {
        // 场景：[[…],[…]] 写法
        val table = table("得到矩阵Z（4行×3列）：[[0.80,0.60,0.90],[0.50,0.90,0.70]]，各指标权重为 w=[0.40,0.30,0.20,0.10]。请计算")
        assertEquals(listOf("第2行", "0.50", "0.90", "0.70"), table.rows[1])
    }

    @Test fun `两组对应数据上下对齐`() {
        // 场景：降水量与产量各五个数，同一观测点应在同一列
        val table = table("资料如下：降水量x（mm）：600、650、700、750、800；粮食产量y（kg/亩）：300、340、380、430、470。请计算")
        assertEquals(listOf("降水量x（mm）", "600", "650", "700", "750", "800"), table.header)
        assertEquals(listOf(listOf("粮食产量y（kg/亩）", "300", "340", "380", "430", "470")), table.rows)
        assertEquals("地区生产总值（单位：亿元）",
            table("某省三个经济区的地区生产总值（单位：亿元）分别为600、300、100，常住人口（单位：万人）分别为2000、1500、1500。请用").header[0])
    }

    @Test fun `逐年数据配上年份`() {
        // 场景：五个年份依次对应五个数；年份数和数据个数对不上时不猜
        val table = table("某市2016—2020年旅游收入（单位：亿元）依次为120、132、145、160、176。请建立模型")
        assertEquals(listOf("年份", "2016", "2017", "2018", "2019", "2020"), table.header)
        assertEquals(1, promptBlocks("某市2016—2020年旅游收入依次为120、132、145。请建立模型").size)
    }

    @Test fun `普通题干原样显示`() {
        // 场景：没有成组数据的题干不拆
        val text = "某地区10个城市的人口数量（单位：万人）分别为：50、60、70、80。请计算均值。"
        assertEquals(listOf(QuizBlock.Paragraph(text)), promptBlocks(text))
    }

    @Test fun `计算答案分步骤并标出结论`() {
        // 场景：熵权法答案。每个结果写成 e1≈… 的算式，能照着写到卷子上，不排成表格
        val blocks = answerBlocks("k=1/ln3≈0.9102。计算各指标信息熵：e1≈0.8173，e2≈0.9835，e3≈0.9999，e4≈0.9372。差异系数d=1−e：d1≈0.1827，d2≈0.0165，d3≈0.0001，d4≈0.0628，Σd≈0.2620。权重w=d/Σd：w1≈0.6972，w2≈0.0628，w3≈0.0003，w4≈0.2396。指标3比重最均衡、熵值最大、权重最小，区分能力最弱；指标1熵值最小、权重最大，区分能力最强。")
        assertEquals(QuizBlock.Step(1, null, listOf(QuizBlock.Formula(listOf("k=1/ln3≈0.9102")))), blocks[0])
        assertEquals(QuizBlock.Step(2, "计算各指标信息熵",
            listOf(QuizBlock.Values(listOf("e1≈0.8173", "e2≈0.9835", "e3≈0.9999", "e4≈0.9372")))), blocks[1])
        assertEquals("权重w=d/Σd", (blocks[3] as QuizBlock.Step).title)
        assertEquals(QuizBlock.Conclusion("结论", "指标3比重最均衡、熵值最大、权重最小，区分能力最弱；指标1熵值最小、权重最大，区分能力最强"), blocks[4])
        assertTrue(blocks.none { it is QuizBlock.Table })
    }

    @Test fun `连写的分条答案逐条分开`() {
        // 场景：①②③ 连成一段，每条自带小标题和几个分号小点
        val blocks = answerBlocks("①技术进步对区域经济发展的影响：推动区域经济结构多样化；推动工业技术进步；推动生活水平的提高。②技术进步对区域劳动就业的影响：技术进步促进区域劳动就业。")
        assertEquals(QuizBlock.Step(1, "技术进步对区域经济发展的影响",
            listOf(QuizBlock.Bullets(listOf("推动区域经济结构多样化", "推动工业技术进步", "推动生活水平的提高")))), blocks[0])
        assertEquals(2, blocks.size)
    }

    @Test fun `分组重新编号时小标题归到下一组`() {
        // 场景：综合性（1）（2），战略性又从（1）开始
        val blocks = answerBlocks("综合性：（1）规划目标的综合性。（2）规划思维方法。战略性：（1）规划时间跨度长；（2）规划尺度较大。")
        assertEquals(QuizBlock.Paragraph("综合性："), blocks[0])
        assertEquals(QuizBlock.Paragraph("战略性："), blocks[3])
        assertEquals(listOf(1, 2, 1, 2), blocks.filterIsInstance<QuizBlock.Step>().map { it.number })
    }

    @Test fun `句中的编号引用不当成分条`() {
        // 场景：x(1)、式（2）只是引用
        val text = "由x(1)与式（2）可得，结果不变。"
        assertEquals(listOf(QuizBlock.Paragraph(text)), answerBlocks(text))
    }

    @Test fun `分数上下排`() {
        // 场景：常见的几种除法；乘积整体在分数线上面，多余括号去掉
        assertEquals("k = {1|ln3} ≈ 0.9102", plain(mathNodes("k=1/ln3≈0.9102")))
        assertEquals("r = {21500|√(25000×18520)} ≈ 0.999", plain(mathNodes("r=21500/√(25000×18520)≈0.999")))
        assertEquals("b = {Σ(xᵢ−x̄)(yᵢ−ȳ)|Σ(xᵢ−x̄)²} = {8|8} = 1", plain(mathNodes("b=Σ(xi−x̄)(yi−ȳ)/Σ(xi−x̄)²=8/8=1")))
        assertEquals("F = {300×200|150²}", plain(mathNodes("F=300×200/150²")))
        assertEquals("H = {2|{1|40}+{1|60}} = 48", plain(mathNodes("H=2/(1/40+1/60)=48")))
        assertEquals("S₄ = {P₁|P₂+P₃+P₄}", plain(mathNodes("S4=P₁/(P₂+P₃+P₄)")))
        assertEquals("g = 1.8^1/10−1", plain(mathNodes("g=1.8^(1/10)−1")))
    }

    @Test fun `单位里的斜杠不当分数`() {
        // 场景：人/平方公里、kg/亩、km/h 是单位
        listOf("ρ = 270人/平方公里", "v = 48（公里/小时）", "y = 384kg/亩", "v = 48km/h").forEach {
            assertEquals(it, plain(mathNodes(it)))
        }
    }

    @Test fun `不完整的括号不会卡死也不丢字`() {
        // 场景：AI 导题偶尔漏括号
        listOf("a = (1+2", "a = 1/", "/", "a = 3/(1+", "b)^", "^(", "(".repeat(200)).forEach {
            assertEquals(it.filter { c -> c !in "{}|" }, plain(mathNodes(it)))
        }
    }

    @Test fun `自带表格或公式的内容交给 Markdown`() {
        // 场景：AI 导题写了 Markdown 表格或 LaTeX；价格里的美元符号不算
        assertTrue(promptBlocks("如表：\n| x | y |\n|---|---|\n| 1 | 2 |").single() is QuizBlock.Rich)
        assertTrue(answerBlocks("由 \$x^2=4\$ 得").single() is QuizBlock.Rich)
        assertTrue(answerBlocks("单价 \$5 和 \$6").single() is QuizBlock.Paragraph)
    }

    @Test fun `并列小标题各成一段`() {
        // 场景：区别题常写成一整段「原理区别：…。应用区别：…」
        val blocks = answerBlocks("原理区别：主成分分析是线性变换；因子分析假设公共因子。应用区别：前者用于降维；后者用于分类。")
        assertEquals(listOf("原理区别", "应用区别"), blocks.map { (it as QuizBlock.Step).title })
        assertTrue(blocks.all { (it as QuizBlock.Step).number == null })
    }

    @Test fun `最后一条后面的新小标题单独成段`() {
        // 场景：聚类步骤（4）后面紧跟「作用：……」
        val blocks = answerBlocks("基本步骤：（1）数据预处理；（2）对结果进行评估。作用：对地理数据进行分类。")
        assertEquals(QuizBlock.Step(2, null, listOf(QuizBlock.Paragraph("对结果进行评估。"))), blocks[2])
        assertEquals(QuizBlock.Paragraph("作用：对地理数据进行分类。"), blocks[3])
    }

    @Test fun `等号不单独留在行尾`() {
        // 场景：一行放不下时，在等号前换行，等号跟着后面的分数走
        assertEquals(listOf("H", "= {2|0.04}", "= 48"),
            mathChunks(mathNodes("H=2/0.04=48")).map { plain(it).trim() })
    }

    @Test fun `算式后的长说明不当算式`() {
        // 场景：公式后面的括号说明里也有等号；短单位仍跟着算式
        assertEquals("A=Σ|S_i − i/n|" to "（A=0 均匀，越大越集中）", mathNote("A=Σ|S_i − i/n|（A=0 均匀，越大越集中）"))
        assertEquals("v=48（公里/小时）" to null, mathNote("v=48（公里/小时）"))
        assertEquals("Sᵢ = 1", plain(mathNodes("S_i=1")))
    }

    @Test fun `正文里写明的下标也换`() {
        // 场景：「累计份额 S_i」在正文里；文件名、普通英文不动
        assertEquals("累计份额 Sᵢ，绝对差 |Sᵢ−i/n|", marked("累计份额 S_i，绝对差 |S_i−i/n|"))
        assertEquals("my_index 与 e1", marked("my_index 与 e1"))
    }

    @Test fun `公式和代入各占一行`() {
        // 场景：先写通式再代入第一个对象
        val blocks = answerBlocks("F(j)=Σw(i)·Z(i,j)：区县1=0.80×0.4=0.32；区县2=0.60×0.4=0.24。排序：区县1>区县2。")
        assertEquals(QuizBlock.Formula(listOf("F(j)=Σw(i)·Z(i,j)：", "区县1=0.80×0.4=0.32", "区县2=0.60×0.4=0.24")), blocks[0])
        assertEquals(QuizBlock.Conclusion("排序", "区县1>区县2"), blocks[1])
    }
}
