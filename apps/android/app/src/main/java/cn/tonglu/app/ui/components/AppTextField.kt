package cn.tonglu.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.tonglu.app.ui.AppColors

@Composable
internal fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current.copy(fontSize = 15.sp),
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    fill: Color = AppColors.ChipIdle,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val field: @Composable (Modifier) -> Unit = { fieldModifier ->
        TextField(
            value = value, onValueChange = onValueChange,
            modifier = if (focused) fieldModifier.border(1.5.dp, AppColors.Accent, shape) else fieldModifier,
            enabled = enabled, readOnly = readOnly, textStyle = textStyle,
            label = label?.let { content -> { ProvideTextStyle(MaterialTheme.typography.labelSmall, content) } },
            placeholder = placeholder, trailingIcon = trailingIcon, isError = isError,
            visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions, singleLine = singleLine, minLines = minLines, maxLines = maxLines,
            interactionSource = source, shape = shape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = fill, unfocusedContainerColor = fill,
                disabledContainerColor = fill, errorContainerColor = fill,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
                focusedTextColor = AppColors.TextPrimary, unfocusedTextColor = AppColors.TextPrimary,
                errorTextColor = AppColors.TextPrimary, disabledTextColor = AppColors.TextMuted,
                focusedLabelColor = AppColors.AccentInk, unfocusedLabelColor = AppColors.TextSecondary,
                errorLabelColor = AppColors.Danger, cursorColor = AppColors.Accent, errorCursorColor = AppColors.Danger,
                focusedPlaceholderColor = AppColors.TextSecondary, unfocusedPlaceholderColor = AppColors.TextSecondary,
            ),
        )
    }
    // 辅助文字留在填充框和焦点描边之外。
    if (supportingText == null) field(modifier)
    else Column(modifier) {
        field(Modifier.fillMaxWidth())
        Surface(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = Color.Transparent,
            contentColor = if (isError) AppColors.Danger else AppColors.TextSecondary) {
            ProvideTextStyle(MaterialTheme.typography.bodySmall, supportingText)
        }
    }
}
