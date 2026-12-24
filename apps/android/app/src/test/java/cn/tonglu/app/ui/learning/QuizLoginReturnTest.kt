package cn.tonglu.app.ui.learning

import cn.tonglu.app.data.AppUiState
import cn.tonglu.app.data.backToMainFromLogin
import cn.tonglu.app.data.consumeQuizReturn
import cn.tonglu.app.data.openLoginPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizLoginReturnTest {
    @Test fun `从刷题室登录后回到刷题室`() {
        // 场景：未登录在刷题室点「去登录」并登录成功，主界面重新出现后进入刷题室（issue #142）
        val login = AppUiState().openLoginPage(fromQuizFloor = true)
        assertTrue(login.returnToQuizFloor)
        assertEquals(QuizReturnAction.Open, quizReturnAction(
            pending = login.returnToQuizFloor, needsSchool = false,
            waitingSchool = false, pickerOpen = false,
        ))
        val (next, opened) = login.consumeQuizReturn()
        assertTrue(opened)
        assertFalse(next.returnToQuizFloor)
    }

    @Test fun `取消登录后回到刷题室`() {
        // 场景：从刷题室点「去登录」后在登录页按返回，回到主界面时仍打开刷题室（issue #142）
        val cancelled = AppUiState().openLoginPage(fromQuizFloor = true).backToMainFromLogin()
        assertTrue(cancelled.previewMode)
        assertTrue(cancelled.returnToQuizFloor)
        assertEquals(QuizReturnAction.Open, quizReturnAction(
            pending = cancelled.returnToQuizFloor, needsSchool = false,
            waitingSchool = false, pickerOpen = false,
        ))
    }

    @Test fun `从别处登录后不进刷题室`() {
        // 场景：从「我的」等其它入口打开登录页并登录，主界面出现后不自动进入刷题室（issue #142）
        val login = AppUiState().openLoginPage(fromQuizFloor = false)
        assertFalse(login.returnToQuizFloor)
        assertEquals(QuizReturnAction.None, quizReturnAction(
            pending = login.returnToQuizFloor, needsSchool = true,
            waitingSchool = false, pickerOpen = false,
        ))
    }

    @Test fun `标记只用一次`() {
        // 场景：从刷题室登录回到刷题室并消费标记后再次回到主界面，不会再次自动进入刷题室（issue #142）
        val login = AppUiState().openLoginPage(fromQuizFloor = true)
        val (afterFirst, firstOpened) = login.consumeQuizReturn()
        assertTrue(firstOpened)
        assertFalse(afterFirst.returnToQuizFloor)
        val (_, secondOpened) = afterFirst.consumeQuizReturn()
        assertFalse(secondOpened)
        assertEquals(QuizReturnAction.None, quizReturnAction(
            pending = afterFirst.returnToQuizFloor, needsSchool = false,
            waitingSchool = false, pickerOpen = false,
        ))
    }

    @Test fun `先选学校再进刷题室`() {
        // 场景：从刷题室登录的账号还没选学校，先让选学校，选完后进入刷题室，放弃选校则清掉标记（issue #142）
        val login = AppUiState().openLoginPage(fromQuizFloor = true)
        assertEquals(QuizReturnAction.PickSchool, quizReturnAction(
            pending = login.returnToQuizFloor, needsSchool = true,
            waitingSchool = false, pickerOpen = false,
        ))
        assertEquals(QuizReturnAction.None, quizReturnAction(
            pending = true, needsSchool = true, waitingSchool = true, pickerOpen = true,
        ))
        assertEquals(QuizReturnAction.Clear, quizReturnAction(
            pending = true, needsSchool = true, waitingSchool = true, pickerOpen = false,
        ))
        assertEquals(QuizReturnAction.Open, quizReturnAction(
            pending = true, needsSchool = false, waitingSchool = true, pickerOpen = false,
        ))
    }
}
