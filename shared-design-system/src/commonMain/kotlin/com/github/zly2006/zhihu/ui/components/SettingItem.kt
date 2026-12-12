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

@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.CardColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.github.zly2006.zhihu.util.ProvideContentColorTextStyle

/** 整行切换；内嵌 Switch 不创建独立点击或语义节点。 */
@Composable
fun SettingItemWithSwitch(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    description: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    settingKey: String? = null,
    highlightedKey: String = "",
    onPositioned: ((rootY: Int) -> Unit)? = null,
    bringIntoViewRequester: BringIntoViewRequester? = null,
) {
    SettingItem(
        modifier = modifier.semantics {
            role = Role.Switch
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        },
        title = title,
        description = description,
        icon = icon,
        checked = checked,
        onCheckedChange = onCheckedChange,
        endAction = {
            if (settingSkinIsMiuix()) {
                MiuixSettingSwitch(checked, null, Modifier.clearAndSetSemantics { }, enabled)
            } else {
                SwitchWithIcon(
                    checked = checked,
                    onCheckedChange = null,
                    modifier = Modifier.clearAndSetSemantics { },
                    enabled = enabled,
                )
            }
        },
        enabled = enabled,
        settingKey = settingKey,
        highlightedKey = highlightedKey,
        onPositioned = onPositioned,
        bringIntoViewRequester = bringIntoViewRequester,
    )
}

@Composable
fun SwitchWithIcon(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: SwitchColors = SwitchDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        thumbContent = {
            if (checked) {
                AppIcon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                )
            } else {
                AppIcon(
                    imageVector = Icons.Filled.Clear,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            }
        },
        enabled = enabled,
        colors = colors,
        interactionSource = interactionSource,
    )
}

@Composable
fun SettingItem(
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    description: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    endAction: (@Composable () -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    shape: Shape = ListItemDefaults.shapes().shape,
    iconShape: Shape = RoundedCornerShape(AppDimens.SettingIconCornerRadius),
    colors: CardColors = CardColors(
        containerColor = appGroupedCardColor(),
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContainerColor = ListItemDefaults.segmentedColors().disabledContainerColor,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    ),
    enabled: Boolean = true,
    settingKey: String? = null,
    highlightedKey: String = "",
    onPositioned: ((rootY: Int) -> Unit)? = null,
    bringIntoViewRequester: BringIntoViewRequester? = null,
) {
    if (settingSkinIsMiuix()) {
        MiuixSettingsRenderer.row(
            modifier = modifier
                .then(
                    if (checked != null && onCheckedChange != null) {
                        Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                    } else {
                        Modifier
                    },
                ).highlightSetting(
                    settingKey = settingKey,
                    highlightedKey = highlightedKey,
                    onPositioned = onPositioned,
                    bringIntoViewRequester = bringIntoViewRequester,
                ),
            title = title,
            description = description,
            icon = icon,
            onClick = onClick,
            endAction = endAction,
            bottomAction = bottomAction,
            rowModifier = contentModifier,
            enabled = enabled,
            iconShape = iconShape,
        )
        return
    }
    val leadingContent: (@Composable () -> Unit)? = icon?.let { content ->
        {
            Surface(
                modifier = Modifier.size(AppDimens.SettingRowIconSize),
                shape = iconShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (enabled) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    colors.disabledContentColor
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    content()
                }
            }
        }
    }
    val trailingContent: (@Composable () -> Unit)? = when {
        endAction != null -> endAction
        onClick != null -> {
            {
                AppIcon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(AppDimens.SettingChevronSize),
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        colors.disabledContentColor
                    },
                )
            }
        }
        else -> null
    }
    if (checked != null && onCheckedChange != null && bottomAction == null && contentModifier == Modifier) {
        SegmentedListItem(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier.highlightSetting(
                settingKey = settingKey,
                highlightedKey = highlightedKey,
                onPositioned = onPositioned,
                bringIntoViewRequester = bringIntoViewRequester,
                shape = shape,
            ),
            enabled = enabled,
            shapes = ListItemDefaults.shapes(shape = shape, selectedShape = shape),
            colors = ListItemDefaults.segmentedColors(
                containerColor = colors.containerColor,
                contentColor = colors.contentColor,
                supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledContainerColor = colors.disabledContainerColor,
                disabledContentColor = colors.disabledContentColor,
                disabledSupportingContentColor = colors.disabledContentColor,
                disabledTrailingContentColor = colors.disabledContentColor,
                selectedContainerColor = colors.containerColor,
                selectedContentColor = colors.contentColor,
                selectedSupportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            contentPadding = ListItemDefaults.ContentPadding,
            verticalAlignment = Alignment.CenterVertically,
            leadingContent = leadingContent,
            supportingContent = description,
            trailingContent = trailingContent,
            content = title,
        )
        return
    }
    // 底部滑杆/输入框必须保留整行宽度；有整行动作且没有底部控件时直接交给官方分段列表项。
    if (onClick != null && bottomAction == null && contentModifier == Modifier) {
        SegmentedListItem(
            onClick = onClick,
            modifier = modifier.highlightSetting(
                settingKey = settingKey,
                highlightedKey = highlightedKey,
                onPositioned = onPositioned,
                bringIntoViewRequester = bringIntoViewRequester,
                shape = shape,
            ),
            enabled = enabled,
            shapes = ListItemDefaults.shapes(shape = shape),
            colors = ListItemDefaults.segmentedColors(
                containerColor = colors.containerColor,
                contentColor = colors.contentColor,
                supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledContainerColor = colors.disabledContainerColor,
                disabledContentColor = colors.disabledContentColor,
                disabledSupportingContentColor = colors.disabledContentColor,
                disabledTrailingContentColor = colors.disabledContentColor,
            ),
            contentPadding = ListItemDefaults.ContentPadding,
            verticalAlignment = Alignment.CenterVertically,
            leadingContent = leadingContent,
            supportingContent = description,
            trailingContent = trailingContent?.let { content ->
                { ProvideTextStyle(MaterialTheme.typography.bodyLarge, content) }
            },
            content = title,
        )
        return
    }
    val compoundModifier = if (checked != null && onCheckedChange != null) {
        modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    } else {
        modifier
    }
    Surface(
        modifier = if (onClick != null) {
            compoundModifier
                .clip(shape)
                .highlightSetting(
                    settingKey = settingKey,
                    highlightedKey = highlightedKey,
                    onPositioned = onPositioned,
                    bringIntoViewRequester = bringIntoViewRequester,
                    shape = shape,
                ).clickable(
                    enabled = enabled,
                    onClick = onClick,
                )
        } else {
            compoundModifier
                .clip(shape)
                .highlightSetting(
                    settingKey = settingKey,
                    highlightedKey = highlightedKey,
                    onPositioned = onPositioned,
                    bringIntoViewRequester = bringIntoViewRequester,
                    shape = shape,
                )
        },
        shape = shape,
        color = if (enabled) colors.containerColor else colors.disabledContainerColor,
        contentColor = if (enabled) {
            colors.contentColor
        } else {
            colors.disabledContentColor
        },
    ) {
        Column(
            contentModifier.padding(
                horizontal = AppDimens.SettingRowHorizontalPadding,
                vertical = AppDimens.FeedCardContentTopPadding,
            ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SettingRowIconSpacing),
            ) {
                leadingContent?.invoke()
                Column(
                    modifier = Modifier
                        .heightIn(min = AppDimens.TouchTarget)
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    ProvideContentColorTextStyle(
                        textStyle = MaterialTheme.typography.bodyLarge,
                        contentColor = if (enabled) {
                            colors.contentColor
                        } else {
                            colors.disabledContentColor
                        },
                    ) {
                        title()
                    }
                    description?.let {
                        ProvideContentColorTextStyle(
                            textStyle = MaterialTheme.typography.bodyMedium,
                            contentColor = if (enabled) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                colors.disabledContentColor
                            },
                        ) {
                            description()
                        }
                    }
                }
                trailingContent?.invoke()
            }
            bottomAction?.let { action ->
                Box(Modifier.fillMaxWidth()) { action() }
            }
        }
    }
}
