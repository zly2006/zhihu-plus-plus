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

package com.github.zly2006.zhihu.platform

import com.github.zly2006.zhihu.data.macosAppDataDirectoryPath
import com.github.zly2006.zhihu.data.macosBackgroundUiDebugDataDirectoryPath
import com.github.zly2006.zhihu.ui.subscreens.MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY
import platform.Foundation.NSHomeDirectory

actual val nativeIsDesktop: Boolean = true

actual val platformName: String = "macOS"

fun isMacosQuitOnWindowCloseEnabled(): Boolean =
    nativeSettingsStore("settings.properties").getBoolean(MACOS_QUIT_ON_WINDOW_CLOSE_PREFERENCE_KEY, false)

actual val isAigcVoteSupported: Boolean = true

actual val isPageTurnSupported: Boolean = true

actual val isAnswerSwipeSupported: Boolean = true

actual val defaultAnswerSwitchMode: String = "off"

internal actual fun nativeAccountFilePath(): String =
    macosBackgroundUiDebugDataDirectoryPath()?.let { "$it/account.json" }
        ?: "${NSHomeDirectory()}/.zhihu-plus-plus/account.json"

internal actual fun nativeAppPrivateDirectoryPath(): String =
    macosAppDataDirectoryPath()

internal actual fun nativeDownloadsDirectoryPath(): String =
    macosBackgroundUiDebugDataDirectoryPath()?.let { "$it/Downloads" }
        ?: "${NSHomeDirectory()}/Downloads"

actual val platformBottomBarItemLimit: Int? = null
