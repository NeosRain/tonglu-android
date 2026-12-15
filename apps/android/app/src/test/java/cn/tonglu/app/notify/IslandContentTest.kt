package cn.tonglu.app.notify

import cn.tonglu.app.data.books.BookRequestStatus
import cn.tonglu.app.data.exam.ExamEvent
import cn.tonglu.app.data.focus.PomodoroClock
import cn.tonglu.app.data.focus.PomodoroPhase
import cn.tonglu.app.data.focus.PomodoroPreset
import cn.tonglu.app.data.focus.PomodoroState
import org.junit.Assert.*
import org.junit.Test

class IslandContentTest {
    private val start = 1796954400000L // 2026-12-11 10:00 北京时间
    private val course = ClassAlarm(start - 900_000, "高数", "3-201", null, "10:00", "11:40", 15)
    private val clock = PomodoroClock(0, start, 0)
    private val focus = PomodoroState("timer", "owner", PomodoroPreset(30, 5, 4), null, "学习",
        PomodoroPhase.Focus, round = 2, createdWall = start, updatedWall = start, boot = 0,
        phaseStartedElapsed = -678_000, deadlineElapsed = 1_122_000, remainingAtStart = 1_800_000)
    private val exam = ExamEvent("exam", "英语四级", date = "2026-12-11", timeText = "10:00-12:00",
        location = "一教 105")
    private val book = IslandBook("book", "线性代数", 1800, BookRequestStatus.ACCEPTED, seller = false)

    @Test fun 长书名小岛保留价格且展开后仍能看全名() {
        // 场景：免费教材交易在小岛显示短书名，展开显示完整标题和交易状态（issue #053）
        val spec = requireNotNull(IslandContent.book(book.copy(title = "大学英语综合教程第二版", price = 0), start))
        assertEquals("大学英语… 免费", spec.chipLeft)
        assertEquals("《大学英语综合教程第二版》 · 免费", spec.title)
        assertEquals("待面交", spec.chipRight)
    }

    @Test fun 课程小岛去掉教室冗余空白和重复分隔() {
        // 场景：课程带校区备注及多个分隔符，右侧优先显示楼号与教室（issue #053）
        assertEquals("3#楼408", IslandContent.shortRoom(" 3#楼 _  408（多媒体） "))
    }

    private val longCourse = course.copy(courseName = "习近平新时代中国特色社会主义思想概论",
        location = "2#楼_中阶一(多媒体)(金山校区)", teacher = "范伟曼", startText = "10:10")

    @Test fun `长课名上课提醒小岛左侧显示上课时间`() {
        // 场景：长课名进入提醒窗口，小岛左侧仍显示上课时间（issue #048）
        assertEquals("10:10 上课", IslandContent.course(longCourse, start - 480_000)?.chipLeft)
    }

    @Test fun `上课提醒小岛右侧显示教室短名`() {
        // 场景：教室带设备和校区注释，小岛右侧只显示楼号和教室（issue #048）
        assertEquals("2#楼中阶一", IslandContent.shortRoom("2#楼_中阶一(多媒体)(金山校区)"))
        assertEquals("2#楼中阶一", IslandContent.course(longCourse, start - 480_000)?.chipRight)
    }

    @Test fun `教室为空时只显示老师`() {
        // 场景：教室为空，短教室缺省且展开卡不留分隔符（issue #048）
        val spec = requireNotNull(IslandContent.course(longCourse.copy(location = " "), start - 480_000))
        assertNull(spec.chipRight)
        assertEquals("10:10 上课 · 范伟曼", spec.text)
    }

    @Test fun `上课提醒展开卡课名只出现一次`() {
        // 场景：展开上课提醒，标题显示原课名，正文是上课时间、完整教室和老师（issue #048）
        val spec = requireNotNull(IslandContent.course(longCourse, start - 480_000))
        assertEquals("习近平新时代中国特色社会主义思想概论", spec.title)
        assertEquals("10:10 上课 · 2#楼_中阶一(多媒体)(金山校区) · 范伟曼", spec.text)
    }

    @Test fun `课前15分钟显示课程胶囊`() {
        // 场景：10:00 上课，09:52 显示时间和教室，保留到期时刻（issue #048）
        val spec = requireNotNull(IslandContent.course(course, start - 480_000))
        assertEquals("10:00 上课", spec.chipLeft)
        assertEquals("3-201", spec.chipRight)
        assertEquals(start, spec.endsAt)
    }

    @Test fun `课前16分钟不显示`() {
        // 场景：离上课 16 分钟，保持隐藏。
        assertNull(IslandContent.course(course, start - 960_000))
    }

    @Test fun `上课时刻撤下`() {
        // 场景：已到上课时刻，撤下课程活动。
        assertNull(IslandContent.course(course, start))
    }

    @Test fun `买家请求被接受显示待面交`() {
        // 场景：卖家接受买家的请求，显示待面交和联系操作。
        val spec = requireNotNull(IslandContent.book(book, start))
        assertEquals("线代 ¥18", spec.chipLeft)
        assertEquals("待面交", spec.chipRight)
        assertEquals(listOf("联系对方"), spec.actions.map { it.label })
    }

    @Test fun `请求待处理显示等卖家`() {
        // 场景：买家的请求待处理，显示等卖家。
        assertEquals("等卖家", IslandContent.book(book.copy(status = BookRequestStatus.PENDING), start)?.chipRight)
    }

    @Test fun `卖家收到新请求显示待处理`() {
        // 场景：卖家收到待处理请求，显示待处理。
        assertEquals("待处理", IslandContent.book(book.copy(status = BookRequestStatus.PENDING, seller = true), start)?.chipRight)
    }

    @Test fun `成交后十分钟内显示已成交`() {
        // 场景：客户端首次观测成交后未满十分钟，显示已成交。
        val done = book.copy(status = BookRequestStatus.DONE, terminalAt = start)
        assertEquals("已成交", IslandContent.book(done, start + 599_999)?.chipRight)
    }

    @Test fun `成交超过十分钟撤下`() {
        // 场景：成交状态展示满十分钟，撤下交易活动。
        val done = book.copy(status = BookRequestStatus.DONE, terminalAt = start)
        assertNull(IslandContent.book(done, start + 600_000))
    }

    @Test fun `被拒绝显示已拒绝后撤下`() {
        // 场景：客户端发现请求被拒绝，展示已拒绝并在十分钟后撤下。
        val declined = book.copy(status = BookRequestStatus.DECLINED, terminalAt = start)
        assertEquals("已拒绝", IslandContent.book(declined, start)?.chipRight)
        assertNull(IslandContent.book(declined, start + 600_000))
    }

    @Test fun `番茄钟专注中显示轮次和剩余`() {
        // 场景：专注第 2/4 轮还剩 18:42，显示剩余比例和控制按钮。
        val spec = requireNotNull(IslandContent.pomodoro(focus, clock))
        assertEquals("专注 2/4", spec.chipLeft)
        assertEquals(62, spec.progress)
        assertEquals(1796955522000L, spec.endsAt)
        assertEquals(listOf("暂停", "结束"), spec.actions.map { it.label })
    }

    @Test fun `番茄钟暂停显示继续按钮`() {
        // 场景：专注已暂停，显示继续操作并冻结剩余时间。
        val spec = requireNotNull(IslandContent.pomodoro(focus.copy(phase = PomodoroPhase.Paused,
            resumePhase = PomodoroPhase.Focus, remainingAtStart = 1_122_000), clock))
        assertEquals(listOf("继续", "结束"), spec.actions.map { it.label })
        assertNull(spec.endsAt)
    }

    @Test fun `番茄钟结束撤下`() {
        // 场景：番茄钟完成，撤下实时活动。
        assertNull(IslandContent.pomodoro(focus.copy(phase = PomodoroPhase.Complete), clock))
    }

    @Test fun `竞赛截止24小时内显示`() {
        // 场景：距报名截止恰好 24 小时，显示对应竞赛倒计时。
        val spec = requireNotNull(IslandContent.competition("contest", "创新大赛", start, true, start - 86_400_000))
        assertEquals(start, spec.endsAt)
        assertTrue(spec.actions.isEmpty())
    }

    @Test fun `竞赛截止超过24小时不显示`() {
        // 场景：报名截止还超过 24 小时，保持隐藏。
        assertNull(IslandContent.competition("contest", "创新大赛", start, true, start - 86_400_001))
    }

    @Test fun `取消订阅撤下`() {
        // 场景：竞赛仍在 24 小时窗口内，取消订阅后撤下。
        assertNull(IslandContent.competition("contest", "创新大赛", start, false, start - 30_000))
    }

    @Test fun `考试当天开考前3小时显示考场`() {
        // 场景：考试当天离开考恰好三小时，显示考场和携带提醒。
        val spec = requireNotNull(IslandContent.exam(exam, start - 10_800_000))
        assertEquals(start, spec.endsAt)
        assertTrue(spec.text.contains("一教 105"))
        assertTrue(spec.text.contains("记得带"))
    }

    @Test fun `考试前一天不显示`() {
        // 场景：次日凌晨的考试已不足三小时，前一天仍保持隐藏。
        assertNull(IslandContent.exam(exam.copy(timeText = "01:00"), 1796916600000L))
    }

    @Test fun `开考后撤下`() {
        // 场景：考试开始后，撤下实时活动。
        assertNull(IslandContent.exam(exam, start + 60_000))
    }

    @Test fun `录音中显示时长和停止按钮`() {
        // 场景：录音进行中，系统从录音起点计时并提供停止操作。
        val spec = requireNotNull(IslandContent.recording(start, start + 727_000))
        assertEquals(start, spec.startedAt)
        assertEquals(listOf("停止"), spec.actions.map { it.label })
        assertNull(spec.chipRight)
    }

    @Test fun `录音停止撤下`() {
        // 场景：录音已经停止，撤下实时活动。
        assertNull(IslandContent.recording(null, start))
    }
}
