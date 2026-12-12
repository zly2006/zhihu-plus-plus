/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize

@Composable
fun AppTextField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    labelText: String = "",
    enabled: Boolean = true,
    readOnly: Boolean = false,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    shape: Shape? = null,
    miuixCornerRadius: Dp? = null,
    miuixInsideMargin: DpSize? = null,
    miuixFocusColor: Color? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    if (settingSkinIsMiuix()) {
        MiuixTextFields.textField(
            state,
            modifier,
            placeholder,
            labelText,
            enabled,
            readOnly,
            lineLimits,
            keyboardOptions,
            onKeyboardAction,
            inputTransformation,
            outputTransformation,
            miuixCornerRadius,
            miuixInsideMargin,
            miuixFocusColor,
            leadingIcon,
            trailingIcon,
        )
        return
    }
    OutlinedTextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        lineLimits = lineLimits,
        label = if (labelText.isEmpty()) null else ({ Text(labelText) }),
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder) }),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        inputTransformation = inputTransformation,
        outputTransformation = outputTransformation,
        labelPosition = TextFieldLabelPosition.Inside(),
        shape = shape ?: OutlinedTextFieldDefaults.roundedShape,
        colors = OutlinedTextFieldDefaults.tonalColors(),
    )
}

/** 安全输入保持同一编辑状态；由原生安全文本框禁止复制和剪切，显隐不重建输入。 */
@Composable
fun AppSecureTextField(
    state: TextFieldState,
    labelText: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    textObfuscationMode: TextObfuscationMode = TextObfuscationMode.Hidden,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    if (settingSkinIsMiuix()) {
        MiuixTextFields.secureTextField(state, labelText, modifier, placeholder, enabled, textObfuscationMode, trailingIcon)
        return
    }
    OutlinedSecureTextField(
        state = state,
        modifier = modifier,
        enabled = enabled,
        label = { Text(labelText) },
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder) }),
        trailingIcon = trailingIcon,
        textObfuscationMode = textObfuscationMode,
        labelPosition = TextFieldLabelPosition.Inside(),
        shape = OutlinedTextFieldDefaults.roundedShape,
        colors = OutlinedTextFieldDefaults.tonalColors(),
    )
}

@Composable
fun AppSearchField(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    containerColor: Color = Color.Unspecified,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    if (settingSkinIsMiuix()) {
        MiuixTextFields.searchField(
            state,
            modifier,
            placeholder,
            keyboardOptions,
            onKeyboardAction,
            inputTransformation,
            outputTransformation,
            containerColor,
            leadingIcon,
            trailingIcon,
        )
        return
    }
    val container = containerColor.takeOrElse { MaterialTheme.colorScheme.surfaceContainerHigh }
    val colors = TextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val textStyle = MaterialTheme.typography.bodyLarge
    val textMeasurer = rememberTextMeasurer()
    val textHeight = with(LocalDensity.current) {
        textMeasurer
            .measure(state.text.toString().ifEmpty { " " }, textStyle, softWrap = false, maxLines = 1)
            .size.height
            .toDp()
    }
    val decorator = TextFieldDefaults.decorator(
        state = state,
        enabled = true,
        lineLimits = TextFieldLineLimits.SingleLine,
        outputTransformation = outputTransformation,
        interactionSource = interactionSource,
        placeholder = if (placeholder.isEmpty()) null else ({ Text(placeholder, style = textStyle, maxLines = 1, overflow = TextOverflow.Ellipsis) }),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        colors = colors,
        container = {
            TextFieldDefaults.Container(
                enabled = true,
                isError = false,
                interactionSource = interactionSource,
                shape = CircleShape,
                colors = colors,
            )
        },
    )
    CompositionLocalProvider(LocalTextSelectionColors provides colors.textSelectionColors) {
        BasicTextField(
            state = state,
            modifier = modifier.defaultMinSize(minWidth = TextFieldDefaults.MinWidth, minHeight = TextFieldDefaults.MinHeight),
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = textStyle.copy(color = textStyle.color.takeOrElse { if (focused) colors.focusedTextColor else colors.unfocusedTextColor }),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            inputTransformation = inputTransformation,
            outputTransformation = outputTransformation,
            cursorBrush = SolidColor(colors.cursorColor),
            interactionSource = interactionSource,
            decorator = { innerTextField ->
                with(decorator) {
                    Decoration {
                        /** Skia 单行字形需要完整的最小高度，不能仅增高外层顶栏。 */
                        Box(Modifier.heightIn(min = textHeight), propagateMinConstraints = true) { innerTextField() }
                    }
                }
            },
        )
    }
}
