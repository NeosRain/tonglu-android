package cn.tonglu.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlinx.coroutines.runBlocking

class GlobalSearchTest {
    private val course = SearchItem(SearchGroup.Course, "1", "数据结构", "张老师")
    private val teacher = SearchItem(SearchGroup.Teacher, "1", "张老师", "数据结构")

    @Test fun 本地课程与老师命中() {
        // 场景：输入数据时，命中课程数据结构和授课老师（全局搜索）
        assertEquals(listOf(course, teacher), searchCourses(" 数据 ", listOf(course, course)))
    }

    @Test fun 计数胶囊过滤() {
        // 场景：切换到课程时，只显示课程组且保留各组总数（全局搜索）
        val results = SearchResults(listOf(course, teacher), null)
        assertEquals(2, results.count(null))
        assertEquals(1, results.count(SearchGroup.Course))
        assertEquals(1, results.count(SearchGroup.Teacher))
        assertEquals(mapOf(SearchGroup.Course to listOf(course)), results.groups(SearchGroup.Course))
    }

    @Test fun 最近搜索去重限量() {
        // 场景：重复搜索时移到最前，超出十条淘汰最旧项（全局搜索）
        val recent = listOf("9","8","7","6","5","4","3","2","1","0")
        assertEquals(listOf("新","5","9","8","7","6","4","3","2","1"), addRecent(addRecent(recent, " 5 "), "新"))
    }

    @Test fun 远程失败不影响本地组() {
        // 场景：远程结果不可用，保留课程、老师、教室和工具（全局搜索）
        val local = listOf(course, teacher, SearchItem(SearchGroup.Room, "2", "101"), SearchItem(SearchGroup.Tool, "3", "成绩"))
        val remote = runBlocking {
            loadSearchGroup<List<SearchItem>>({ assertEquals("未部署", it.message) }) { throw java.io.IOException("未部署") }
        }
        assertEquals(setOf(SearchGroup.Course, SearchGroup.Teacher, SearchGroup.Room, SearchGroup.Tool),
            SearchResults(local, remote).groups(null).keys)
    }
}
