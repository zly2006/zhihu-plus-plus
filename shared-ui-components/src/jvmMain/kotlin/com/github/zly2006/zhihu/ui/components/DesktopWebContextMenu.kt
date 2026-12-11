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

import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.theme.LocalMiuixStyle
import com.github.zly2006.zhihu.theme.MiuixStyle
import javafx.scene.Scene

private val WebContextMenuStylesheets by lazy {
    mapOf(
        MiuixStyle.HYPEROS_3 to "web-context-hyperos3.css",
        MiuixStyle.HYPEROS_4 to "web-context-hyperos4.css",
    ).mapValues { (_, name) -> checkNotNull(WebPageBrowser::class.java.getResource(name)).toExternalForm() }
}

@Composable
internal fun desktopWebContextMenuStyle(): MiuixStyle? = if (settingSkinIsMiuix()) LocalMiuixStyle.current else null

/** 样式属于 JavaFX 菜单窗口，不注入网页，也不替换 WebKit 的编辑命令。 */
internal fun Scene.updateDesktopWebContextMenuStyle(style: MiuixStyle?) {
    val active = style?.let(WebContextMenuStylesheets::get)
    stylesheets.removeAll { it != active && it in WebContextMenuStylesheets.values }
    if (active != null && active !in stylesheets) stylesheets.add(active)
}
