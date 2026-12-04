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

package com.github.zly2006.zhihu.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AppKit.NSColor
import platform.AppKit.NSColorSpace
import platform.AppKit.NSSystemColorsDidChangeNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue

@Composable
actual fun currentSystemInDarkTheme(): Boolean = isSystemInDarkTheme()

@Composable
@OptIn(ExperimentalForeignApi::class)
actual fun platformDynamicThemeSeedColor(): Color? {
    var accentColor by remember { mutableStateOf(readSystemAccentColor()) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        var active = true
        val observer = center.addObserverForName(NSSystemColorsDidChangeNotification, null, NSOperationQueue.mainQueue) {
            if (active) accentColor = readSystemAccentColor()
        }
        accentColor = readSystemAccentColor()
        onDispose {
            active = false
            center.removeObserver(observer)
        }
    }
    return accentColor
}

@OptIn(ExperimentalForeignApi::class)
private fun readSystemAccentColor(): Color? {
    /** AppKit 不保证强调色的色彩空间；转换失败时不能把默认蓝色冒充系统来源。 */
    val color = NSColor.controlAccentColor.colorUsingColorSpace(NSColorSpace.sRGBColorSpace) ?: return null
    return Color(color.redComponent.toFloat(), color.greenComponent.toFloat(), color.blueComponent.toFloat(), color.alphaComponent.toFloat())
}

/** macOS 没有属于页面的系统状态栏，窗口 chrome 的主题由宿主设置。 */
@Composable
actual fun PlatformSystemBarEffect(darkTheme: Boolean) = Unit
