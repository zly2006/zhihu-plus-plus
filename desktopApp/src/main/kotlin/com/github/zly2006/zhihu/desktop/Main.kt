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

package com.github.zly2006.zhihu.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.github.zly2006.zhihu.theme.ZhihuTheme
import com.github.zly2006.zhihu.ui.DesktopZhihuMain
import java.awt.Rectangle

fun main() {
    System.setProperty("java.awt.im.style", "below-the-spot")
    application {
        val windowState = remember { loadDesktopWindowState() }
        var lastFloatingBounds by remember { mutableStateOf<Rectangle?>(windowState.toFloatingRectangleOrNull()) }
        LaunchedEffect(windowState.placement, windowState.position, windowState.size) {
            windowState.toFloatingRectangleOrNull()?.let { lastFloatingBounds = it }
        }
        Window(
            onCloseRequest = {
                saveDesktopWindowState(windowState, lastFloatingBounds)
                exitApplication()
            },
            state = windowState,
            title = "Zhihu++",
            icon = painterResource("desktop-icon.png"),
        ) {
            ZhihuTheme {
                DesktopZhihuMain()
            }
        }
    }
}
