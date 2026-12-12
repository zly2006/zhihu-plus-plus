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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults as MiuixTextFieldDefaults
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

internal actual object MiuixTextFields {
    @Composable
    actual fun textField(
        state: TextFieldState,
        modifier: Modifier,
        placeholder: String,
        labelText: String,
        enabled: Boolean,
        readOnly: Boolean,
        lineLimits: TextFieldLineLimits,
        keyboardOptions: KeyboardOptions,
        onKeyboardAction: KeyboardActionHandler?,
        inputTransformation: InputTransformation?,
        outputTransformation: OutputTransformation?,
        miuixCornerRadius: Dp?,
        miuixInsideMargin: DpSize?,
        miuixFocusColor: Color?,
        leadingIcon: @Composable (() -> Unit)?,
        trailingIcon: @Composable (() -> Unit)?,
    ) {
        MiuixTextField(
            state = state,
            modifier = modifier,
            label = labelText.ifEmpty { placeholder },
            useLabelAsPlaceholder = labelText.isEmpty(),
            enabled = enabled,
            readOnly = readOnly,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            inputTransformation = inputTransformation,
            outputTransformation = outputTransformation,
            insideMargin = miuixInsideMargin ?: MiuixTextFieldDefaults.InsideMargin,
            cornerRadius = miuixCornerRadius ?: MiuixTextFieldDefaults.CornerRadius,
            // 提示文字沿用 Miuix 默认色，不与正文同色；禁用时再淡化。
            colors = MiuixTextFieldDefaults.textFieldColors(
                labelColor = if (enabled) MiuixTheme.colorScheme.onSecondaryContainer else MiuixTheme.colorScheme.disabledOnSurface,
                borderColor = miuixFocusColor ?: MiuixTheme.colorScheme.primary,
            ),
            leadingIcon = leadingIcon?.let { icon -> { Box(Modifier.padding(end = 8.dp)) { icon() } } },
            trailingIcon = trailingIcon,
        )
    }

    @Composable
    actual fun secureTextField(
        state: TextFieldState,
        labelText: String,
        modifier: Modifier,
        placeholder: String,
        enabled: Boolean,
        textObfuscationMode: TextObfuscationMode,
        trailingIcon: @Composable (() -> Unit)?,
    ) {
        val interaction = remember { MutableInteractionSource() }
        val focused by interaction.collectIsFocusedAsState()
        val radius = MiuixTextFieldDefaults.CornerRadius
        val margin = MiuixTextFieldDefaults.InsideMargin
        val colors = MiuixTextFieldDefaults.textFieldColors()
        val contentColor = if (enabled) MiuixTheme.colorScheme.onBackground else MiuixTheme.colorScheme.disabledOnSurface
        BasicSecureTextField(
            state = state,
            modifier = modifier,
            enabled = enabled,
            textObfuscationMode = textObfuscationMode,
            interactionSource = interaction,
            textStyle = MiuixTheme.textStyles.main.copy(color = contentColor),
            cursorBrush = SolidColor(colors.borderColor),
            decorator = { innerTextField ->
                Row(
                    modifier = Modifier
                        .squircleBackground(colors.backgroundColor, radius)
                        .squircleBorder(if (focused) 2.dp else 0.dp, colors.borderColor, radius)
                        .padding(horizontal = margin.width, vertical = margin.height),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                ) {
                    CompositionLocalProvider(LocalContentColor provides contentColor, MiuixContentColor provides contentColor) {
                        Column(Modifier.weight(1f)) {
                            MiuixText(labelText, color = colors.labelColor, style = MiuixTheme.textStyles.footnote1)
                            Box {
                                if (state.text.isEmpty() && placeholder.isNotEmpty()) {
                                    MiuixText(placeholder, color = colors.labelColor, style = MiuixTheme.textStyles.main)
                                }
                                innerTextField()
                            }
                        }
                        trailingIcon?.invoke()
                    }
                }
            },
        )
    }

    @Composable
    actual fun searchField(
        state: TextFieldState,
        modifier: Modifier,
        placeholder: String,
        keyboardOptions: KeyboardOptions,
        onKeyboardAction: KeyboardActionHandler?,
        inputTransformation: InputTransformation?,
        outputTransformation: OutputTransformation?,
        containerColor: Color,
        leadingIcon: @Composable (() -> Unit)?,
        trailingIcon: @Composable (() -> Unit)?,
    ) {
        val background = if (containerColor == Color.Unspecified) MiuixTheme.colorScheme.surfaceContainerHigh else containerColor
        MiuixTextField(
            state = state,
            /** 固定外层底色，避免输入框焦点动画改变搜索栏背景。 */
            modifier = modifier.squircleBackground(background, AppDimens.SearchBarHeightMiuix),
            label = placeholder,
            useLabelAsPlaceholder = true,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = TextFieldLineLimits.SingleLine,
            inputTransformation = inputTransformation,
            outputTransformation = outputTransformation,
            insideMargin = MiuixTextFieldDefaults.InsideMargin,
            cornerRadius = AppDimens.SearchBarHeightMiuix,
            textStyle = MiuixTheme.textStyles.main.copy(fontWeight = FontWeight.Normal),
            colors = MiuixTextFieldDefaults.textFieldColors(
                backgroundColor = Color.Transparent,
                labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                borderColor = Color.Transparent,
            ),
            cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
            leadingIcon = leadingIcon?.let { icon -> { Box(Modifier.padding(end = 8.dp)) { icon() } } },
            trailingIcon = trailingIcon,
        )
    }
}
