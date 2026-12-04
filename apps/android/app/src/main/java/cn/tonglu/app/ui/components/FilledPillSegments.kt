package cn.tonglu.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.tonglu.app.ui.AppColors

@Composable
internal fun FilledPillSegments(labels: List<String>, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(AppColors.ChipIdle)
        .padding(horizontal = 3.dp).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val isSelected = index == selected
            val fill = if (isSelected) AppColors.SurfaceOpaque else Color.Transparent
            TextButton(
                onClick = { onSelect(index) },
                enabled = enabled,
                modifier = Modifier.weight(1f).semantics {
                    this.selected = isSelected
                    role = Role.RadioButton
                },
                shape = shape,
                contentPadding = PaddingValues(horizontal = 8.dp),
                colors = ButtonDefaults.textButtonColors(
                    containerColor = fill,
                    disabledContainerColor = fill,
                    contentColor = if (isSelected) AppColors.AccentInk else AppColors.TextSecondary,
                ),
            ) { Text(label, textAlign = TextAlign.Center) }
        }
    }
}
