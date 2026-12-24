package cn.tonglu.app.notify

import cn.tonglu.app.data.books.BookRequestStatus
import cn.tonglu.app.data.books.CourierOrder
import cn.tonglu.app.data.books.TradeSeen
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
    private val book = IslandBook("book", "线性代数", 1800, BookRequestStatus.ACCEPTED, seller = false, changedAt = start)

    @Test fun 课程小岛去掉教室冗余空白和重复分隔() {
        // 场景：课程带校区备注及多个分隔符，右侧优先显示楼号与教室（issue #053）
        assertEquals("3#楼408", IslandContent.shortRoom(" 3#楼 _  408（多媒体） "))
    }

    private val longCourse = course.copy(courseName = "习近平新时代中国特色社会主义思想概论",
        location = "2#楼_中阶一(多媒体)(金山校区)", teacher = "范伟曼", startText = "10:10")

    @Test fun `上课提醒小岛右侧显示教室短名`() {
        // 场景：教室带设备和校区注释，小岛右侧只显示楼号和教室（issue #048）
        assertEquals("2#楼中阶一", IslandContent.shortRoom("2#楼_中阶一(多媒体)(金山校区)"))
        assertEquals("2#楼中阶一", IslandContent.course(longCourse, start - 480_000)?.chipRight)
    }

    @Test fun `课前16分钟不显示`() {
        // 场景：离上课 16 分钟，保持隐藏。
        assertNull(IslandContent.course(course, start - 960_000))
    }

    @Test fun `上课时刻撤下`() {
        // 场景：已到上课时刻，撤下课程活动。
        assertNull(IslandContent.course(course, start))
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

    @Test fun 上课提醒先说去哪间教室() {
        // 场景：10:00 的高数，09:52 时标题是教室和课名，正文是上课时间和剩余分钟，不画进度条（island-v5）
        val spec = requireNotNull(IslandContent.course(course, start - 480_000))
        assertEquals("3-201 · 高数", spec.title)
        assertEquals("10:00 上课，还有 8 分钟", spec.text)
        assertEquals("高数", spec.chipLeft)
        assertEquals("3-201", spec.chipRight)
        assertNull(spec.progress)
        assertEquals(start, spec.endsAt)
    }

    @Test fun 不满一分钟按一分钟说() {
        // 场景：还差 30 秒上课，正文不出现 0 分钟（island-v5）
        assertEquals("10:00 上课，还有 1 分钟", IslandContent.course(course, start - 30_000)?.text)
    }

    @Test fun 不能准时刷新时不写剩余分钟() {
        // 场景：没有精确闹钟权限，正文只写上课时间，避免分钟数过时（island-v5）
        assertEquals("10:00 上课", IslandContent.course(course, start - 480_000, minutes = false)?.text)
    }

    @Test fun 长课名在小岛左侧换成上课时间() {
        // 场景：课名太长放不下，小岛左侧显示上课时间，展开后仍是完整课名（issue #048）
        val spec = requireNotNull(IslandContent.course(longCourse, start - 480_000))
        assertEquals("10:10 上课", spec.chipLeft)
        assertEquals("2#楼中阶一 · 习近平新时代中国特色社会主义思想概论", spec.title)
    }

    @Test fun 没有教室时标题只有课名() {
        // 场景：教室为空，标题不留分隔符，右侧不显示（issue #048）
        val spec = requireNotNull(IslandContent.course(longCourse.copy(location = " "), start - 480_000))
        assertNull(spec.chipRight)
        assertEquals("习近平新时代中国特色社会主义思想概论", spec.title)
    }

    @Test fun 卖家同意后提醒买家并能联系() {
        // 场景：卖家刚同意，标题说结果，正文是书名和价格，没有进度条，十分钟后收起（island-v5）
        val spec = requireNotNull(IslandContent.book(book, start))
        assertEquals("卖家同意了", spec.title)
        assertEquals("《线性代数》 · ¥18", spec.text)
        assertEquals("线代", spec.chipLeft)
        assertEquals("已同意", spec.chipRight)
        assertNull(spec.progress)
        assertEquals(listOf("联系对方"), spec.actions.map { it.label })
        assertNull(IslandContent.book(book, start + 600_000))
    }

    @Test fun 自己刚做的操作不提醒自己() {
        // 场景：买家刚发出请求、卖家刚点同意，都不弹给操作的人（island-v5）
        assertNull(IslandContent.book(book.copy(status = BookRequestStatus.PENDING), start))
        assertNull(IslandContent.book(book.copy(seller = true), start))
    }

    @Test fun 有人想买时提醒卖家() {
        // 场景：卖家收到新请求，免费的书写免费（island-v5）
        val spec = requireNotNull(IslandContent.book(
            book.copy(status = BookRequestStatus.PENDING, seller = true, price = 0), start))
        assertEquals("有人想要你的书", spec.title)
        assertEquals("《线性代数》 · 免费", spec.text)
    }

    @Test fun 被拒绝和成交都只说一次结果() {
        // 场景：请求被拒绝或已成交，说明结果且不再给联系按钮（island-v5）
        val declined = requireNotNull(IslandContent.book(book.copy(status = BookRequestStatus.DECLINED, canContact = true), start))
        assertEquals("卖家没同意", declined.title)
        assertTrue(declined.actions.isEmpty())
        assertEquals("已成交", IslandContent.book(book.copy(status = BookRequestStatus.DONE), start)?.chipRight)
    }

    @Test fun 状态没变时不重新计时() {
        // 场景：每次刷新都读到同一状态，变化时间不动；状态变了才重新计时；旧的已结束交易不提醒（island-v5）
        val first = TradeSeen.next(null, BookRequestStatus.PENDING, 100)
        assertEquals(TradeSeen(BookRequestStatus.PENDING, 100), TradeSeen.next(first, BookRequestStatus.PENDING, 900))
        assertEquals(TradeSeen(BookRequestStatus.ACCEPTED, 900), TradeSeen.next(first, BookRequestStatus.ACCEPTED, 900))
        assertEquals(TradeSeen(BookRequestStatus.DONE, 0), TradeSeen.next(null, BookRequestStatus.DONE, 900))
        assertEquals(first, TradeSeen.parse(first.text()))
        assertNull(TradeSeen.parse("坏数据"))
    }

    @Test fun 番茄钟一轮一段() {
        // 场景：第 2 轮共 4 轮，这轮 30 分钟还剩 18:42，进度走到第二段的 38%（island-v5）
        val spec = requireNotNull(IslandContent.pomodoro(focus, clock))
        assertEquals("专注中", spec.title)
        assertEquals("第 2 轮，共 4 轮 · 学习", spec.text)
        assertEquals("专注 2/4", spec.chipLeft)
        assertEquals(4, spec.segments)
        assertEquals(400, spec.progressMax)
        assertEquals(138, spec.progress)
        assertEquals(1796955522000L, spec.endsAt)
        assertEquals(listOf("暂停", "结束"), spec.actions.map { it.label })
    }

    @Test fun 番茄钟暂停时写明剩余时间() {
        // 场景：暂停后倒计时停住，标题和小岛都写剩余时间，按钮变成继续（island-v5）
        val spec = requireNotNull(IslandContent.pomodoro(focus.copy(phase = PomodoroPhase.Paused,
            resumePhase = PomodoroPhase.Focus, remainingAtStart = 1_122_000), clock))
        assertEquals("专注已暂停 · 剩 18:42", spec.title)
        assertEquals("18:42", spec.chipRight)
        assertEquals(listOf("继续", "结束"), spec.actions.map { it.label })
        assertNull(spec.endsAt)
    }

    @Test fun 休息时这一轮算走完() {
        // 场景：第 2 轮专注结束进入休息，前两段填满（island-v5）
        val spec = requireNotNull(IslandContent.pomodoro(focus.copy(phase = PomodoroPhase.Rest,
            deadlineElapsed = 240_000), clock))
        assertEquals("休息中", spec.title)
        assertEquals(200, spec.progress)
    }

    private val order = CourierOrder("order", "菜鸟驿站", "3 号宿舍楼", "小件", "", 300, "ACCEPTED", true, "12")

    @Test fun 发单人看到有人接单和送达() {
        // 场景：我发的单被接走再送到，三段进度依次点亮，送到后提示确认（island-v5）
        val accepted = requireNotNull(IslandContent.courier(order, start, start - 1000))
        assertEquals("有同学接单了", accepted.title)
        assertEquals("菜鸟驿站 → 3 号宿舍楼", accepted.text)
        assertEquals("已接单", accepted.chipRight)
        assertEquals(3, accepted.segments)
        assertEquals(100, accepted.progress)
        assertEquals("sent", accepted.deepLink.id)
        val delivered = requireNotNull(IslandContent.courier(order.copy(status = "DELIVERED"), start, start - 1000))
        assertEquals("快递送到了", delivered.title)
        assertEquals(200, delivered.progress)
    }

    @Test fun 接单人只在送到前看到() {
        // 场景：我接的单，送到前提醒目的地，标记送达后撤下（island-v5）
        val taken = order.copy(mine = false)
        assertEquals("记得送到 3 号宿舍楼", IslandContent.courier(taken, start, start - 1000)?.title)
        assertNull(IslandContent.courier(taken.copy(status = "DELIVERED"), start, start - 1000))
    }

    @Test fun 快递过了约定时间两小时就撤下() {
        // 场景：没人点确认，约定送达时间过去两小时后不再占着小岛，也不再轮询（island-v5）
        assertNotNull(IslandContent.courier(order, start, start + 7_199_999))
        assertNull(IslandContent.courier(order, start, start + 7_200_000))
        assertFalse(IslandContent.courierPending(order, start, start + 7_200_000))
    }

    @Test fun 待接单时不上岛但继续查() {
        // 场景：刚发单还没人接，不显示，但要隔一阵查一次，过期后停止（island-v5）
        val open = order.copy(status = "OPEN")
        assertNull(IslandContent.courier(open, start, start - 1000))
        assertTrue(IslandContent.courierPending(open, start, start - 1000))
        assertFalse(IslandContent.courierPending(open, start, start))
    }
}
