package cn.tonglu.app.data.school

import org.junit.Assert.*
import org.junit.Test

class CommunityScopeTest {
    @Test fun `默认本校`() {
        // 场景：第一次打开已选学校的社区，范围默认为本校。
        assertEquals(CommunityScope.SCHOOL, defaultCommunityScope("mine"))
    }

    @Test fun `非本校作者显示校名标签`() {
        // 场景：帖子来自其他学校，有简称时显示简称。
        assertEquals("沈建大", postSchoolLabel("mine", SchoolBadge("other", "沈阳建筑大学", "沈建大")))
    }

    @Test fun `本校作者不显示校名标签`() {
        // 场景：帖子来自本校，标题旁没有学校标签。
        assertNull(postSchoolLabel("mine", SchoolBadge("mine", "辽宁大学", "辽大")))
    }
}
