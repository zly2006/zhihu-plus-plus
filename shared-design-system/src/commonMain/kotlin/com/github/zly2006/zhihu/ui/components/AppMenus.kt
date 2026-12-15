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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTooltip(label: String, above: Boolean = false, content: @Composable () -> Unit) {
    val containerColor = Color(0xFF262626)
    val contentColor = Color.White
    if (settingSkinIsMiuix()) {
        MiuixMenus.tooltip(label, above, containerColor, contentColor, content)
    } else {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(if (above) TooltipAnchorPosition.Above else TooltipAnchorPosition.Below),
            tooltip = {
                PlainTooltip(containerColor = containerColor, contentColor = contentColor) {
                    Text(label, color = contentColor)
                }
            },
            state = rememberTooltipState(),
            content = content,
        )
    }
}

/** 三点图标就是菜单锚点；展开状态和每项动作由原页面持有。 */
@Composable
fun AppMoreMenu(
    expanded: Boolean,
    onExpand: () -> Unit,
    onDismissRequest: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    menuModifier: Modifier = Modifier,
    enabled: Boolean = true,
    renderInRootScaffold: Boolean = true,
    compact: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box {
        AppIconButton(
            onClick = onExpand,
            enabled = enabled,
            modifier = if (compact) modifier else modifier.size(AppDimens.TouchTarget),
            compact = compact,
        ) {
            AppIcon(
                Icons.Default.MoreVert,
                contentDescription,
                Modifier.size(if (compact) AppDimens.IconSizeCompact else AppDimens.IconSizeMedium),
                tint = if (enabled) appPageActionColor() else LocalContentColor.current,
            )
        }
        AppDropdownMenu(expanded, onDismissRequest, menuModifier, renderInRootScaffold = renderInRootScaffold, content = content)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    renderInRootScaffold: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixMenus.dropdownMenu(expanded, onDismissRequest, modifier, offset, renderInRootScaffold, content)
        return
    }
    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(MenuAnchorPosition.Below, offset),
    ) {
        AppDropdownMenuContent(modifier, content)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppDropdownMenuContent(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (settingSkinIsMiuix()) {
        MiuixMenus.dropdownMenuContent(modifier, content)
    } else {
        DropdownMenuGroup(
            shapes = MenuDefaults.groupShape(index = 0, count = 1),
            modifier = modifier.verticalScroll(rememberScrollState()),
            content = content,
        )
    }
}

data class AppSelectionOption(
    val label: String,
    val testTag: String? = null,
    val summary: String? = null,
)

/** 选中时由 [onSelect] 收起菜单并应用选项，点外部或返回时才调用 [onDismissRequest]。 */
@Composable
fun AppSelectionDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    options: List<AppSelectionOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    renderInRootScaffold: Boolean = true,
) {
    if (!LocalAppOverlayVisibility.current()) return
    if (settingSkinIsMiuix()) {
        MiuixMenus.selectionDropdown(options, selectedIndex, true, expanded, onDismissRequest, onSelect, renderInRootScaffold, modifier, offset)
    } else {
        AppDropdownMenu(expanded, onDismissRequest, modifier, offset, renderInRootScaffold) {
            options.forEachIndexed { index, option ->
                SelectableDropdownMenuItem(
                    selected = index == selectedIndex,
                    text = { Text(option.label) },
                    onClick = { onSelect(index) },
                    shapes = MenuDefaults.itemShape(index = index, count = options.size),
                    modifier = option.testTag?.let { Modifier.testTag(it) } ?: Modifier,
                    trailingContent = if (index == selectedIndex) {
                        { AppIcon(Icons.Default.Check, contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    if (settingSkinIsMiuix()) {
        MiuixMenus.dropdownMenuItem(text, onClick, modifier, leadingIcon, trailingIcon, enabled)
    } else {
        DropdownMenuItem(
            onClick = onClick,
            text = text,
            shape = MenuDefaults.standaloneItemShape,
            modifier = modifier,
            leadingIcon = leadingIcon,
            trailingContent = trailingIcon,
            enabled = enabled,
        )
    }
}

/** 普通标签、图标和勾选交给 H4 原生行；包含独立尾部动作的菜单仍使用内容插槽。 */
@Composable
fun AppDropdownMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentColor: Color = Color.Unspecified,
    selected: Boolean? = null,
) {
    val row = modifier.semantics {
        role = if (selected == null) Role.Button else Role.RadioButton
        if (selected != null) this.selected = selected
    }
    val color = if (enabled) contentColor else Color.Unspecified
    if (useMiuixHyperOS4Style()) {
        MiuixMenus.glassDropdownMenuItem(text, onClick, row, icon, enabled, selected == true, color)
        return
    }
    AppDropdownMenuItem(
        text = { Text(text, color = color, maxLines = if (selected != null) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis) },
        onClick = onClick,
        modifier = row,
        leadingIcon = icon?.let { { AppIcon(it, null, tint = color.takeOrElse { LocalContentColor.current }) } },
        trailingIcon = if (selected == true) ({ AppIcon(Icons.Default.Check, null) }) else null,
        enabled = enabled,
    )
}
