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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.DropdownMenuPopupPositionProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.delay

/** 整行打开选择菜单，当前值只展示；选择生效前等待菜单退场。 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingItemSelect(
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit,
    description: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    summaries: List<String?>? = null,
    enabled: Boolean = true,
    fieldModifier: Modifier = Modifier,
    settingKey: String? = null,
    highlightedKey: String = "",
    onPositioned: ((rootY: Int) -> Unit)? = null,
    bringIntoViewRequester: BringIntoViewRequester? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    var pendingSelection by remember { mutableStateOf<Int?>(null) }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOptions by rememberUpdatedState(options)
    val currentOnSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(enabled) {
        if (!enabled) {
            expanded = false
            pendingSelection = null
        }
    }
    // 先等菜单退场再执行可能切换主题的动作，避免 handler 引用已销毁的 dispatcher。
    LaunchedEffect(pendingSelection, enabled) {
        val index = pendingSelection ?: return@LaunchedEffect
        delay(150)
        if (currentEnabled && index in currentOptions.indices) currentOnSelect(index)
        pendingSelection = null
    }
    val current = options.getOrElse(selectedIndex) { "" }

    if (settingSkinIsMiuix()) {
        MiuixSettingsRenderer.select(
            modifier = modifier,
            title = title,
            description = description,
            icon = icon,
            options = options,
            selectedIndex = selectedIndex,
            summaries = summaries,
            enabled = enabled,
            fieldModifier = fieldModifier,
            settingKey = settingKey,
            highlightedKey = highlightedKey,
            onPositioned = onPositioned,
            bringIntoViewRequester = bringIntoViewRequester,
            expanded = expanded,
            onExpandedChange = { if (!it || currentEnabled) expanded = it },
            onSelect = { if (currentEnabled) pendingSelection = it },
        )
        return
    }

    // 设置行不是文本输入框，使用锚定整行右端的 Expressive Popup；保持整行可点，不伪装成 menuAnchor 输入框。
    Box(modifier = modifier) {
        SettingItem(
            modifier = Modifier.semantics { role = Role.DropdownList },
            title = title,
            description = description,
            icon = icon,
            onClick = if (enabled) {
                { expanded = true }
            } else {
                null
            },
            endAction = {},
            bottomAction = {
                SettingSelectValue(
                    text = current,
                    enabled = enabled,
                    expanded = expanded,
                    modifier = fieldModifier.fillMaxWidth(),
                )
            },
            enabled = enabled,
            settingKey = settingKey,
            highlightedKey = highlightedKey,
            onPositioned = onPositioned,
            bringIntoViewRequester = bringIntoViewRequester,
        )
        Box(modifier = Modifier.align(Alignment.BottomEnd)) {
            DropdownMenuPopup(
                expanded = expanded && enabled,
                onDismissRequest = { expanded = false },
                popupPositionProvider = EndAnchoredMenuPositionProvider,
            ) {
                DropdownMenuGroup(
                    shapes = MenuDefaults.groupShape(index = 0, count = 1),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                ) {
                    options.forEachIndexed { index, label ->
                        val summary = summaries?.getOrNull(index)
                        SelectableDropdownMenuItem(
                            selected = index == selectedIndex,
                            enabled = enabled,
                            onClick = {
                                expanded = false
                                if (currentEnabled) pendingSelection = index
                            },
                            text = {
                                Column {
                                    Text(label)
                                    if (summary != null) {
                                        Text(
                                            text = summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                            shapes = MenuDefaults.itemShape(index = index, count = options.size),
                            selectedLeadingIcon = {
                                AppIcon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

/** 菜单右缘对齐锚点右缘（设置行右端）、自上而下展开；放不下时整体收进窗口内。 */
private object EndAnchoredMenuPositionProvider : DropdownMenuPopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset(
        x = (anchorBounds.right - popupContentSize.width)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
        y = anchorBounds.bottom
            .coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
    )

    override val transformOrigin: TransformOrigin
        get() = TransformOrigin(pivotFractionX = 1f, pivotFractionY = 0f)
}

/** 选择行右侧的当前值；只展示，整行负责打开菜单。 */
@Composable
private fun SettingSelectValue(
    text: String,
    enabled: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
            modifier = Modifier.weight(1f, fill = false),
        )
        AppIcon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(AppDimens.IconSizeSmall),
        )
    }
}
