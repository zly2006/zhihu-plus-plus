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

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.github.zly2006.zhihu.i18n.WidgetsStrings

/** 只切换菜单呈现，调用方继续持有当前窗口的像素坐标和 focusable 契约。 */
@Composable
fun AppContextMenuPopup(
    popupPositionProvider: PopupPositionProvider,
    onDismissRequest: () -> Unit,
    properties: PopupProperties,
    content: @Composable () -> Unit,
) {
    if (settingSkinIsMiuix()) {
        if (!LocalAppOverlayVisibility.current()) return
        MiuixPrimitives.contextMenu(popupPositionProvider, onDismissRequest, properties, content)
    } else {
        Popup(
            popupPositionProvider = popupPositionProvider,
            onDismissRequest = onDismissRequest,
            properties = properties,
            content = content,
        )
    }
}

/** 平台仅转发框架提供的选区动作；Material 保留原 provider。 */
@Composable
expect fun AppTextContextMenuSkin(content: @Composable () -> Unit)

@Composable
internal fun AppLegacyTextToolbarSkin(content: @Composable () -> Unit) {
    val miuix = settingSkinIsMiuix()
    val platformToolbar = LocalTextToolbar.current
    val toolbar = remember { AppSelectionTextToolbar() }
    DisposableEffect(toolbar, miuix) { onDispose { toolbar.hide() } }
    CompositionLocalProvider(LocalTextToolbar provides if (miuix) toolbar else platformToolbar) {
        content()
    }
    val menu = toolbar.menu
    if (miuix && menu != null) {
        AppContextMenuPopup(
            popupPositionProvider = remember(menu.bounds) { SelectionToolbarPositionProvider(menu.bounds) },
            onDismissRequest = toolbar::hide,
            properties = PopupProperties(focusable = false),
        ) {
            AppDropdownMenuContent(Modifier.testTag("text_selection_menu")) {
                menu.actions.forEach { action ->
                    AppDropdownMenuItem(
                        text = { Text(action.label) },
                        onClick = {
                            toolbar.hide()
                            action.onClick()
                        },
                        modifier = Modifier.testTag("text_selection_${action.key}"),
                    )
                }
            }
        }
    }
}

internal class AppSelectionTextToolbar : TextToolbar {
    data class Action(
        val key: String,
        val label: String,
        val onClick: () -> Unit,
    )

    data class Menu(
        val bounds: Rect,
        val actions: List<Action>,
    )

    var menu by mutableStateOf<Menu?>(null)
        private set

    override val status: TextToolbarStatus
        get() = if (menu != null) TextToolbarStatus.Shown else TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) = showMenu(rect, onCopyRequested, onPasteRequested, onCutRequested, onSelectAllRequested, null)

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
        onAutofillRequested: (() -> Unit)?,
    ) {
        val actions = listOfNotNull(
            onCopyRequested?.let { Action("copy", WidgetsStrings.copy, it) },
            onPasteRequested?.let { Action("paste", WidgetsStrings.paste, it) },
            onCutRequested?.let { Action("cut", WidgetsStrings.cut, it) },
            onSelectAllRequested?.let { Action("select_all", WidgetsStrings.selectAll, it) },
            onAutofillRequested?.let { Action("autofill", WidgetsStrings.autofill, it) },
        )
        menu = actions.takeIf { it.isNotEmpty() }?.let { Menu(rect, it) }
    }

    override fun hide() {
        menu = null
    }
}
