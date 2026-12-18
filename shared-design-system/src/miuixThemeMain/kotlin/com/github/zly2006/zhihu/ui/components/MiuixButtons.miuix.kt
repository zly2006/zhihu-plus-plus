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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SliderState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.SearchBoxClear
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.FloatingActionButton as MiuixFloatingActionButton
import top.yukonga.miuix.kmp.basic.FloatingActionButtonDefaults as MiuixFabDefaults
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.RadioButton as MiuixRadioButton
import top.yukonga.miuix.kmp.basic.Slider as MiuixSlider
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.theme.LocalContentColor as MiuixContentColor

internal actual object MiuixButtons {
    @Composable
    actual fun iconButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, colors: IconButtonColors, compact: Boolean, content: @Composable () -> Unit) {
        val buttonModifier = if (compact) modifier.minimumInteractiveComponentSize() else modifier
        // 玻璃材质不能表达任意实色容器，显式配色及无 enabled API 的禁用态保留原生按钮。
        if (enabled && useMiuixHyperOS4Style() && colors == IconButtonDefaults.iconButtonColors()) {
            val glassModifier = if (compact) buttonModifier else modifier.sizeIn(minWidth = AppDimens.TouchTarget, minHeight = AppDimens.TouchTarget)
            GlassIconButton(
                onClick = onClick,
                modifier = glassModifier.semantics(mergeDescendants = true) { role = Role.Button },
                backdrop = miuixGlassBackdrop(),
                style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme),
                size = if (compact) AppDimens.IconButtonMinSize else AppDimens.TouchTarget,
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.contentColor, MiuixContentColor provides colors.contentColor) { content() }
            }
            return
        }
        MiuixIconButton(
            onClick,
            buttonModifier.semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
            },
            enabled,
            backgroundColor = if (enabled) colors.containerColor else colors.disabledContainerColor,
            minHeight = AppDimens.IconButtonMinSize,
            minWidth = AppDimens.IconButtonMinSize,
        ) {
            val foreground = if (enabled) colors.contentColor else colors.disabledContentColor
            CompositionLocalProvider(LocalContentColor provides foreground, MiuixContentColor provides foreground) { content() }
        }
    }

    @Composable
    actual fun searchClearButton(onClick: () -> Unit, modifier: Modifier, contentDescription: String) {
        MiuixIconButton(onClick = onClick, modifier = modifier) {
            AppIcon(
                imageVector = remember { MiuixIcons.Symbol.SearchBoxClear.toImageVector() },
                contentDescription = contentDescription,
                modifier = Modifier.size(AppDimens.IconSizeMedium),
                tint = MiuixTheme.colorScheme.onSurfaceContainerHighest,
            )
        }
    }

    @Composable
    actual fun floatingActionButton(onClick: () -> Unit, modifier: Modifier, shape: Shape?, containerColor: Color?, contentColor: Color?, shadowElevation: Dp?, content: @Composable () -> Unit) {
        val container = containerColor ?: MiuixTheme.colorScheme.primary
        val foreground = contentColor ?: if (containerColor == null) MiuixTheme.colorScheme.onPrimary else contentColorFor(container)
        MiuixFloatingActionButton(
            onClick = onClick,
            modifier = modifier,
            shape = shape ?: CircleShape,
            containerColor = container,
            shadowElevation = shadowElevation ?: MiuixFabDefaults.ShadowElevation,
        ) {
            CompositionLocalProvider(LocalContentColor provides foreground, MiuixContentColor provides foreground) { content() }
        }
    }

    @Composable
    actual fun filledTonalIconButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, colors: IconButtonColors, content: @Composable () -> Unit) {
        if (enabled && useMiuixHyperOS4Style() && colors == IconButtonDefaults.filledTonalIconButtonColors()) {
            GlassIconButton(
                onClick = onClick,
                modifier = modifier
                    .sizeIn(minWidth = AppDimens.TouchTarget, minHeight = AppDimens.TouchTarget)
                    .semantics(mergeDescendants = true) { role = Role.Button },
                backdrop = miuixGlassBackdrop(),
                style = GlassDefaults.style(LocalAppTheme.current.isDarkTheme),
                size = AppDimens.TouchTarget,
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.contentColor, MiuixContentColor provides colors.contentColor) { content() }
            }
            return
        }
        MiuixIconButton(
            onClick,
            modifier.semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
            },
            enabled,
            backgroundColor = if (enabled) colors.containerColor else colors.disabledContainerColor,
            minHeight = AppDimens.IconButtonMinSize,
            minWidth = AppDimens.IconButtonMinSize,
        ) {
            CompositionLocalProvider(LocalContentColor provides if (enabled) colors.contentColor else colors.disabledContentColor) { content() }
        }
    }

    @Composable
    actual fun iconToggleButton(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier, enabled: Boolean, colors: IconToggleButtonColors, content: @Composable () -> Unit) {
        MiuixIconButton(
            { onCheckedChange(!checked) },
            modifier.semantics(mergeDescendants = true) {
                role = Role.Checkbox
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                if (!enabled) disabled()
            },
            enabled,
            backgroundColor = when {
                !enabled -> colors.disabledContainerColor
                checked -> colors.checkedContainerColor
                else -> colors.containerColor
            },
            minHeight = AppDimens.IconButtonMinSize,
            minWidth = AppDimens.IconButtonMinSize,
        ) {
            val foreground = when {
                !enabled -> colors.disabledContentColor
                checked -> colors.checkedContentColor
                else -> colors.contentColor
            }
            CompositionLocalProvider(LocalContentColor provides foreground, MiuixContentColor provides foreground) { content() }
        }
    }

    @Composable
    actual fun textButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, contentColor: Color) {
        MiuixTextButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(
                color = Color.Transparent,
                disabledColor = Color.Transparent,
                textColor = if (contentColor == Color.Unspecified) MiuixTheme.colorScheme.primary else contentColor,
            ),
        )
    }

    @Composable
    actual fun textButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, contentColor: Color, contentPadding: PaddingValues?, content: @Composable RowScope.() -> Unit) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            insideMargin = contentPadding ?: ButtonDefaults.InsideMargin,
            colors = ButtonDefaults.buttonColors(
                color = Color.Transparent,
                disabledColor = Color.Transparent,
                contentColor = if (contentColor == Color.Unspecified) MiuixTheme.colorScheme.primary else contentColor,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) { content() }
        }
    }

    @Composable
    actual fun button(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        // 默认次级底色难以区分禁用态，主操作使用 primary。
        MiuixButton(onClick, modifier, enabled, colors = ButtonDefaults.buttonColorsPrimary()) { MiuixText(text) }
    }

    @Composable
    actual fun button(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, containerColor: Color?, contentColor: Color?, shape: Shape?, contentPadding: PaddingValues?, content: @Composable RowScope.() -> Unit) {
        val container = containerColor ?: MiuixTheme.colorScheme.primary
        val foreground = contentColor ?: if (containerColor == null) MiuixTheme.colorScheme.onPrimary else contentColorFor(container)
        // 原生 Button 仅支持统一圆角，自定义 Shape 由外层裁切。
        MiuixButton(
            onClick = onClick,
            modifier = if (shape == null) modifier else modifier.clip(shape),
            enabled = enabled,
            cornerRadius = if (shape == null) ButtonDefaults.CornerRadius else 0.dp,
            insideMargin = contentPadding ?: ButtonDefaults.InsideMargin,
            colors = if (containerColor == null) {
                ButtonDefaults.buttonColorsPrimary(color = container, contentColor = foreground)
            } else {
                // 自定义底色表达的是状态（如已赞），临时禁用时保留底色，只淡化内容，不套用主按钮的禁用色。
                ButtonDefaults.buttonColors(
                    color = container,
                    disabledColor = container,
                    contentColor = foreground,
                    disabledContentColor = foreground.copy(alpha = foreground.alpha * 0.38f),
                )
            },
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) { content() }
        }
    }

    @Composable
    actual fun outlinedButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        MiuixTextButton(text, onClick, modifier, enabled = enabled)
    }

    @Composable
    actual fun outlinedButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, containerColor: Color?, contentColor: Color?, shape: Shape?, content: @Composable RowScope.() -> Unit) {
        val container = containerColor ?: MiuixTheme.colorScheme.secondaryVariant
        val foreground = contentColor ?: if (containerColor == null) MiuixTheme.colorScheme.onSecondaryVariant else contentColorFor(container)
        MiuixButton(
            onClick = onClick,
            modifier = if (shape == null) modifier else modifier.clip(shape),
            enabled = enabled,
            cornerRadius = if (shape == null) ButtonDefaults.CornerRadius else 0.dp,
            colors = ButtonDefaults.buttonColors(color = container, contentColor = foreground),
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) { content() }
        }
    }

    @Composable
    actual fun chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        chip({ MiuixText(label, style = LocalAppSkinTokens.current.footnote1) }, selected, onClick, modifier, enabled, null, null)
    }

    @Composable
    actual fun chip(label: @Composable () -> Unit, selected: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, leadingIcon: (@Composable () -> Unit)?, trailingIcon: (@Composable () -> Unit)?) {
        MiuixButton(
            onClick = onClick,
            modifier = modifier
                .amoledControlOutline(RoundedCornerShape(AppDimens.CompactCornerRadius), enabled && !selected)
                .semantics { this.selected = selected },
            enabled = enabled,
            minWidth = AppDimens.ChipMinWidth,
            minHeight = AppDimens.ChipHeight,
            cornerRadius = AppDimens.CompactCornerRadius,
            insideMargin = PaddingValues(horizontal = AppDimens.ChipHorizontalPadding),
            colors = ButtonDefaults.buttonColors(
                color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.secondaryContainer,
                contentColor = if (selected) LocalAppSkinTokens.current.onPrimary else LocalAppSkinTokens.current.onSurface,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides MiuixContentColor.current) {
                ProvideTextStyle(LocalAppSkinTokens.current.footnote1) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        leadingIcon?.invoke()
                        label()
                        trailingIcon?.invoke()
                    }
                }
            }
        }
    }

    @Composable
    actual fun checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier, enabled: Boolean) {
        MiuixCheckbox(if (checked) ToggleableState.On else ToggleableState.Off, onClick = onCheckedChange?.let { { it(!checked) } }, modifier = modifier, enabled = enabled)
    }

    @Composable
    actual fun radioButton(selected: Boolean, onClick: () -> Unit, modifier: Modifier, enabled: Boolean) {
        MiuixRadioButton(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
        )
    }

    @Composable
    actual fun slider(state: SliderState, onValueChange: (Float) -> Unit, modifier: Modifier, enabled: Boolean, onValueChangeFinished: (() -> Unit)?) {
        MiuixSlider(
            value = state.value,
            onValueChange = onValueChange,
            modifier = modifier.padding(horizontal = AppDimens.Space8).then(
                if (enabled) {
                    Modifier
                } else {
                    Modifier.clearAndSetSemantics {
                        disabled()
                        progressBarRangeInfo = ProgressBarRangeInfo(state.value, state.trackRange, state.steps)
                    }
                },
            ),
            enabled = enabled,
            valueRange = state.trackRange,
            steps = state.steps,
            onValueChangeFinished = onValueChangeFinished,
        )
    }
}
