package cn.tonglu.app.data.coursebank

import org.junit.Assert.*
import org.junit.Test

internal fun bank115(name: String) = CourseBankInfo(name, name, name, null, 1, 12, emptyMap(),
    "", 0, 0, null, false, false, "PUBLISHED")

/** 只应答课程列表的假接口。Compose 会比较参数，equals 也要能答。 */
internal fun courseListApi(course: String): CourseBankApi =
    java.lang.reflect.Proxy.newProxyInstance(CourseBankApi::class.java.classLoader, arrayOf(CourseBankApi::class.java)) { proxy, method, args ->
        when (method.name) {
            "bankCourses" -> listOf(CourseCount(course, 1))
            "equals" -> proxy === args[0]
            "hashCode" -> System.identityHashCode(proxy)
            else -> error("不该调用 ${method.name}")
        }
    } as CourseBankApi

class ScheduleBanksTest {
    @Test fun 课表里有题库的课排成推荐其余收起() {
        // 场景：十一门课只有四门能刷，另外七门收起（issue #115）
        val names = listOf("语文", "数学", "英语", "物理")
        val rest = listOf("体育", "音乐", "地理", "历史", "政治", "化学", "生物")
        val result = scheduleBanks(names + rest, names.map(::bank115)) { emptySet() }
        assertEquals(names, result.rows.map { it.name })
        assertEquals(rest, result.missing)
    }

    @Test fun 课名写法不同也能对上() {
        // 场景：全半角和空格不同，匹配后只保留课表首个名称（issue #115）
        val result = scheduleBanks(listOf("高数 Ａ", "高数A"), listOf(bank115("高数a"))) { emptySet() }
        assertEquals("高数 Ａ", result.rows.single().name)
        assertTrue(result.missing.isEmpty())
    }

    @Test fun 多份题库取排在最前且能下载的() {
        // 场景：自己的待审排第一，推荐后面首份已发布题库（issue #115）
        val bank = bank115("英语")
        val result = scheduleBanks(listOf("英语"), listOf(bank.copy(id = "a", mine = true, status = "REVIEWING"),
            bank.copy(id = "b"), bank.copy(id = "c"))) { emptySet() }
        assertEquals("b", result.rows.single().info.id)
    }

    @Test fun 只有自己导入的题库时仍能下载同学的() {
        // 场景：本机只有自己导入的版本，仍显示可下题数（issue #115）
        val row = scheduleBanks(listOf("英语"), listOf(bank115("英语"))) { setOf("local:英语") }.rows.single()
        assertFalse(row.downloaded)
        assertEquals("本机已有 · 12 题可下", row.label)
    }
}
