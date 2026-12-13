package cn.tonglu.app.ui.classroom

import cn.tonglu.app.data.ClassroomBuilding
import org.junit.Assert.assertEquals
import org.junit.Test

class ClassroomBuildingChipsTest {
    private val buildings = listOf(
        ClassroomBuilding("a", "A楼"), ClassroomBuilding("b", "B楼"), ClassroomBuilding("c", "C楼"),
    )

    @Test fun 楼名缩短() {
        // 场景：楼名前有一个或多个学院，显示首个学院简称与楼号（#035）
        assertEquals("信息 1 号楼", shortBuildingName("信息工程学院 1 号楼"))
        assertEquals("理学 2 号楼", shortBuildingName("理学院 化工机械学院 2 号楼"))
        assertEquals("图书馆", shortBuildingName("临江校区·图书馆"))
    }

    @Test fun 上次选的楼排第一() {
        // 场景：重新进入时，上次选的楼紧跟全部并选中，其余按频次和名称排序（#035）
        val row = buildingChips(buildings, ClassroomLocation(building = "b"), mapOf("c" to 5))
        assertEquals(listOf("全部", "B楼", "C楼", "A楼"), row.chips.map { it.label })
        assertEquals(listOf("b"), row.chips.filter { it.selected }.map { it.code })
        assertEquals(listOf("全部", "A楼", "B楼", "C楼"),
            buildingChips(buildings.reversed(), ClassroomLocation()).chips.map { it.label })
    }

    @Test fun 超过八栋才有更多() {
        // 场景：楼栋从三栋增加到八栋再到九栋，仅九栋显示更多（#035）
        val nine = (1..9).map { ClassroomBuilding("$it", "$it 号楼") }
        assertEquals(false, buildingChips(buildings, ClassroomLocation()).more)
        assertEquals(false, buildingChips(nine.take(8), ClassroomLocation()).more)
        assertEquals(true, buildingChips(nine, ClassroomLocation()).more)
    }

    @Test fun 单校区不显示校区() {
        // 场景：未标注楼栋不算独立校区，只有两个明确校区才显示校区选择（#035）
        val one = buildings + ClassroomBuilding("d", "临江校区·D楼")
        assertEquals(false, buildingChips(buildings, ClassroomLocation()).showCampus)
        assertEquals(false, buildingChips(one, ClassroomLocation()).showCampus)
        assertEquals(true, buildingChips(one + ClassroomBuilding("e", "金山校区 E楼"),
            ClassroomLocation("临江校区")).showCampus)
    }

    @Test fun 不同校区同名楼可区分() {
        // 场景：全部校区下两栋楼短名相同，胶囊保留校区以便直接区分（#035）
        val both = listOf(ClassroomBuilding("a", "临江校区·一号楼"), ClassroomBuilding("b", "金山校区 一号楼"))
        assertEquals(listOf("全部", "临江校区·一号楼", "金山校区 一号楼"),
            buildingChips(both, ClassroomLocation()).chips.map { it.label })
        assertEquals(listOf("全部", "一号楼"),
            buildingChips(both, ClassroomLocation("临江校区")).chips.map { it.label })
    }

    @Test fun 加载中显示骨架() {
        // 场景：等待结果时展示三行骨架，失败或已有结果时移除（#035）
        assertEquals(3, classroomSkeletonRows(hasResults = false, failed = false))
        assertEquals(0, classroomSkeletonRows(hasResults = false, failed = true))
        assertEquals(0, classroomSkeletonRows(hasResults = true, failed = false))
    }
}
