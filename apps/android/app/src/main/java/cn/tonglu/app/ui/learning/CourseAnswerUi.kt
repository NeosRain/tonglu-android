package cn.tonglu.app.ui.learning

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.tonglu.app.data.coursebank.*
import cn.tonglu.app.ui.AppColors

@Composable
internal fun AnswerReference(q: CourseQuestion) {
    val answer = q.answerText().trim()
    if (q.type in setOf("single", "multi", "judge", "blank")) {
        if (answer.isNotEmpty()) Text("参考答案  $answer", color = AppColors.AccentInk)
    } else if (answer.isNotEmpty()) {
        Text("参考答案", color = AppColors.AccentInk, style = MaterialTheme.typography.titleSmall)
        QuizAnswer(answer)
    }
    QuizPoints(q.points, collapsed = answer.isNotEmpty())
    q.explanation?.let { QuizAnswer(it, color = AppColors.TextSecondary) }
}

@Composable
internal fun RatingButtons(enabled: Boolean, selected: SelfRating? = null, rate: (SelfRating) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SelfRating.entries.forEach { rating ->
            val ink = when (rating) {
                SelfRating.UNKNOWN -> AppColors.Danger
                SelfRating.FUZZY -> AppColors.TextSecondary
                SelfRating.KNOWN -> AppColors.AccentInk
            }
            Button(onClick = { rate(rating) }, enabled = enabled, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ink.copy(alpha = .1f), contentColor = ink),
                contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text((if (rating == selected) "✓ " else "") + rating.label)
            }
        }
    }
}
