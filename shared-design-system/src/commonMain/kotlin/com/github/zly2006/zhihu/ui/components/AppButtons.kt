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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.FloatingActionButtonElevation
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.IconToggleButtonColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    compact: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.iconButton(onClick, modifier, enabled, colors, compact, content)
        return
    }
    IconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        content = content,
    )
}

@Composable
fun AppSearchClearButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.searchClearButton(onClick, modifier, contentDescription)
    } else {
        AppIconButton(onClick = onClick, modifier = modifier) {
            AppIcon(
                imageVector = Icons.Default.Clear,
                contentDescription = contentDescription,
                modifier = Modifier.size(AppDimens.Space20),
                tint = LocalAppSkinTokens.current.onSurfaceVariantActions,
            )
        }
    }
}

/** Material elevation 无公开数值；跨皮肤阴影须用 [shadowElevation]。 */
@Composable
fun AppFloatingActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    containerColor: Color? = null,
    contentColor: Color? = null,
    elevation: FloatingActionButtonElevation? = null,
    shadowElevation: Dp? = null,
    content: @Composable () -> Unit,
) {
    require(elevation == null || shadowElevation == null) { "Specify either Material elevation or shared shadowElevation, not both" }
    if (settingSkinIsMiuix()) {
        require(elevation == null) { "Material FAB elevation is not supported by Miuix; use shadowElevation" }
        MiuixButtons.floatingActionButton(onClick, modifier, shape, containerColor, contentColor, shadowElevation, content)
        return
    }
    val container = containerColor ?: FloatingActionButtonDefaults.containerColor
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = shape ?: FloatingActionButtonDefaults.shape,
        containerColor = container,
        contentColor = contentColor ?: contentColorFor(container),
        elevation = elevation ?: shadowElevation?.let { FloatingActionButtonDefaults.elevation(it, it, it, it) }
            ?: FloatingActionButtonDefaults.elevation(),
        content = content,
    )
}

@Composable
fun AppFilledTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
    content: @Composable () -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.filledTonalIconButton(onClick, modifier, enabled, colors, content)
        return
    }
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        content = content,
    )
}

/** 评论和私信的发送键共用触区、就绪提示与发送中状态。 */
@Composable
fun AppComposerSendButton(
    onClick: () -> Unit,
    label: String,
    enabled: Boolean,
    sending: Boolean,
    modifier: Modifier = Modifier,
) {
    val skin = LocalAppSkinTokens.current
    val miuix = settingSkinIsMiuix()
    val ready = enabled && !sending
    AppFilledTonalIconButton(
        onClick = onClick,
        modifier = modifier.size(AppDimens.TouchTarget).semantics { contentDescription = label },
        enabled = ready,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (miuix) skin.onSurface else skin.primary,
            contentColor = if (miuix) skin.surface else skin.onPrimary,
            disabledContainerColor = if (sending) skin.surfaceContainerHigh else Color.Transparent,
            disabledContentColor = if (sending) appPageActionColor() else skin.disabledOnSurface,
        ),
    ) {
        if (sending) {
            AppSpinner(size = AppDimens.IconSizeCompact, color = LocalContentColor.current)
        } else {
            AppIcon(
                if (ready) Icons.AutoMirrored.Filled.Send else Icons.AutoMirrored.Outlined.Send,
                contentDescription = null,
                modifier = Modifier.size(AppDimens.IconSizeMedium),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconToggleButtonColors = IconButtonDefaults.iconToggleButtonColors(),
    content: @Composable () -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.iconToggleButton(checked, onCheckedChange, modifier, enabled, colors, content)
        return
    }
    IconToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = IconButtonDefaults.toggleableShapes(),
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = Color.Unspecified,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.textButton(text, onClick, modifier, enabled, contentColor)
        return
    }
    TextButton(
        onClick = onClick,
        shapes = M3ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = M3ButtonDefaults.textButtonColors(contentColor = contentColor),
    ) {
        Text(text = text)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.textButton(onClick, modifier, enabled, contentColor, contentPadding, content)
        return
    }
    TextButton(
        onClick = onClick,
        shapes = M3ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        contentPadding = contentPadding ?: M3ButtonDefaults.TextButtonContentPadding,
        colors = if (contentColor == Color.Unspecified) {
            M3ButtonDefaults.textButtonColors()
        } else {
            M3ButtonDefaults.textButtonColors(contentColor = contentColor)
        },
        content = content,
    )
}

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.button(text, onClick, modifier, enabled)
        return
    }
    AppButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        Text(text)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null,
    shape: Shape? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.button(onClick, modifier, enabled, containerColor, contentColor, shape, contentPadding, content)
        return
    }
    val colors = if (containerColor == null && contentColor == null) {
        M3ButtonDefaults.buttonColors()
    } else {
        val container = containerColor ?: MaterialTheme.colorScheme.primary
        M3ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = contentColor ?: contentColorFor(container),
        )
    }
    if (shape == null) {
        Button(
            onClick = onClick,
            shapes = M3ButtonDefaults.shapes(),
            modifier = modifier,
            enabled = enabled,
            contentPadding = contentPadding ?: M3ButtonDefaults.ContentPadding,
            colors = colors,
            content = content,
        )
    } else {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            contentPadding = contentPadding ?: M3ButtonDefaults.ContentPadding,
            colors = colors,
            content = content,
        )
    }
}

@Composable
fun AppOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.outlinedButton(text, onClick, modifier, enabled)
        return
    }
    AppOutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    ) {
        Text(text)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null,
    shape: Shape? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.outlinedButton(onClick, modifier, enabled, containerColor, contentColor, shape, content)
        return
    }
    val colors = if (containerColor == null && contentColor == null) {
        M3ButtonDefaults.outlinedButtonColors()
    } else {
        M3ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor ?: Color.Transparent,
            contentColor = contentColor ?: MaterialTheme.colorScheme.primary,
        )
    }
    if (shape == null) {
        OutlinedButton(
            onClick = onClick,
            shapes = M3ButtonDefaults.shapes(),
            modifier = modifier,
            enabled = enabled,
            colors = colors,
            content = content,
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape,
            colors = colors,
            content = content,
        )
    }
}

@Composable
fun AppChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.chip(label, selected, onClick, modifier, enabled)
        return
    }
    FilterChip(
        border = amoledControlBorder(enabled && !selected) ?: FilterChipDefaults.filterChipBorder(enabled, selected),
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        label = { Text(label) },
    )
}

@Composable
fun AppChip(
    label: @Composable () -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.chip(label, selected, onClick, modifier, enabled, leadingIcon, trailingIcon)
        return
    }
    FilterChip(
        border = amoledControlBorder(enabled && !selected) ?: FilterChipDefaults.filterChipBorder(enabled, selected),
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        label = label,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
    )
}

@Composable
fun AppCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.checkbox(checked, onCheckedChange, modifier, enabled)
        return
    }
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
fun AppRadioButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.radioButton(selected, onClick, modifier, enabled)
        return
    }
    RadioButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
fun AppSlider(
    state: SliderState,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixButtons.slider(state, onValueChange, modifier, enabled, onValueChangeFinished)
        return
    }
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
    )
}
