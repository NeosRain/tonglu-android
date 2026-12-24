package cn.tonglu.app.ui.learning

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import cn.tonglu.app.data.english.*
import cn.tonglu.app.data.english.DailySentenceStore
import cn.tonglu.app.data.listening.PracticeMode
import cn.tonglu.app.data.listening.PracticeStore

/**
 * 做题那条线的完成记录（来自 [PracticeStore]，与听力/题库**共用同一份作答存储**）。
 *
 * 为什么单列出来（plan §5 第 2 条要求「四个入口都带**可验证的完成记录**」）：
 * 今日卡的单词进度读的是 `english_events`，而做题记录存在 `PracticeStore` 里 ——
 * 两条线各记各的，**以前卡上完全看不到做题那条线**：练了半天，卡片还说「今日已练 0 个词」，
 * 看起来像没生效。这里把三个数如实读出来一起显示。
 */
internal data class PracticeRecord(
    /**
     * 今日**例句**线的**作答**数。
     *
     * ⚠️ 目前**恒为 0**，而且**不是**卡上那句「例句：今日已朗读 N 句」的数据源 ——
     * 例句页的挖空是**纯展示**（把词换成横线、自己心里补、再点「看原文」对照），
     * 没有输入也没有判定，**根本不存在作答**。留这个字段只是为了：
     * 将来例句真做了「可判定的填空」时，不用再改结构。
     * 例句那条线现在读的是 DailySentenceStore.spokenToday()（朗读计次，按天归零）。
     */
    val todaySentence: Int = 0,
    /** 今日**题库**自测（含词汇诊断）做了几题。 */
    val todayQuiz: Int = 0,
    /** 今日**听说材料自带题**做了几题。 */
    val todayMaterial: Int = 0,
    val answered: Int = 0,
    val wrong: Int = 0,
) {
    /**
     * 「一次练习」这条线 = **除例句外的一切作答**（题库自测 + 听说材料自带题）。
     * 用户口径：单词走单词的，答案走答案的 —— 例句的朗读不是答案，所以单列一条线。
     */
    val todayPractice: Int get() = todayQuiz + todayMaterial
}

/**
 * 从作答记录里算「今日已练多少题 / 累计答过多少题 / 错题多少」。
 *
 * 抽成**纯函数**是为了能被单测钉住：`store` 要文件系统，JVM 测试给不了；
 * 而这里正是最容易写错的一步 —— 「今日」必须用**当天 0 点**而不是 24 小时前，
 * 「练了几题」必须按 `questionKey` **去重**（同一题连答三次算一题）。
 */
internal fun practiceRecordOf(
    rows: List<cn.tonglu.app.data.listening.QuestionAttempt>,
    dayStart: Long,
    wrongKeys: Set<String>,
): PracticeRecord = PracticeRecord(
    todaySentence = distinctToday(rows, dayStart) { it.mode == PracticeMode.SENTENCE },
    todayQuiz = distinctToday(rows, dayStart) { it.mode == PracticeMode.QUIZ },
    todayMaterial = distinctToday(rows, dayStart) { it.mode == PracticeMode.MATERIAL },
    answered = rows.map { it.questionKey }.distinct().size,
    wrong = wrongKeys.size,
)

/**
 * 「今日做了几题」的统一算法：只数今天的、按题目键去重、可再按来源筛选。
 *
 * 抽出来是因为三条线（例句 / 题库 / 材料）必须**用同一把尺子**——
 * 各写各的迟早会出现「同一次作答在 A 线算 1、在 B 线算 2」。
 */
private fun distinctToday(
    rows: List<cn.tonglu.app.data.listening.QuestionAttempt>,
    dayStart: Long,
    match: (cn.tonglu.app.data.listening.QuestionAttempt) -> Boolean,
): Int = rows.filter { it.answeredAt >= dayStart && match(it) }.map { it.questionKey }.distinct().size
