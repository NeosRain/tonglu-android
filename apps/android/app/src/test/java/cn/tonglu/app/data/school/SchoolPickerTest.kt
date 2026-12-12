package cn.tonglu.app.data.school

import org.junit.Assert.*
import org.junit.Test

class SchoolPickerTest {
    private val building = SchoolInfo("building", "沈阳建筑大学", city = "沈阳", aliases = listOf("沈建大"))
    private val dalian = SchoolInfo("dalian", "大连理工大学", city = "大连", campuses = listOf(
        SchoolCampus("a", "凌水"), SchoolCampus("b", "开发区"),
    ))

    @Test fun `按简称过滤`() {
        // 场景：目录登记了学校简称，搜索简称，列表只保留匹配学校。
        assertEquals(listOf(building), groupSchools(listOf(building, dalian), "沈建大").single().schools)
    }

    @Test fun `按城市分组排序`() {
        // 场景：名单中的城市顺序打乱，生成目录，按城市名称拼音排序。
        assertEquals(listOf("大连", "沈阳"), groupSchools(listOf(building, dalian), "").map { it.city })
    }

    @Test fun `多校区学校需要选校区`() {
        // 场景：选择有两个校区的学校，选择流程进入校区页。
        assertTrue(dalian.needsCampusChoice)
        assertFalse(building.needsCampusChoice)
    }
}
