package cn.tonglu.app.ui.classroom

import cn.tonglu.app.data.ClassroomBuilding
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassroomFilterTest {
    @Test fun 时段只能单选() {
        // 场景：从现在点选 3-4，再切换 5-6，每次仅当前项高亮（12-12 条目 5）
        val selected = ClassroomPeriodSelection().select(2)
        assertEquals(listOf(2), listOf(null, 1, 2, 3, 4, 5, 6).filter { selected.isSelected(it) })
        assertEquals(3..3, selected.select(3).range)
    }

    @Test fun 楼栋可按中文包含搜索() {
        // 场景：没有拼音依赖，输入带空格的中文关键词，仅返回匹配楼栋（12-12 条目 5）
        val buildings = listOf(ClassroomBuilding("a", "信息工程学院"), ClassroomBuilding("b", "理学院"))
        assertEquals(listOf("a"), buildings.searchBuildings(" 信息 ").map { it.code })
    }

    @Test fun 记住上次选择的楼栋() {
        // 场景：重新进入页面，从上次保存的内容恢复校区与楼栋（12-12 条目 5）
        val saved = ClassroomLocation("临江校区", "b1").encode(Gson())
        assertEquals(ClassroomLocation("临江校区", "b1"), restoreLocation(saved, Gson()))
    }

    @Test fun 校区筛选不猜测未标注楼栋() {
        // 场景：两个校区有同名楼，筛选临江校区时排除其他和未标注楼栋（12-12 条目 5）
        val buildings = listOf(ClassroomBuilding("a", "临江校区·一号楼"),
            ClassroomBuilding("b", "金山校区 一号楼"), ClassroomBuilding("c", "一号楼"))
        assertEquals(listOf("a"), buildings.inCampus("临江校区").map { it.code })
    }
}
