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

package com.github.zly2006.zhihu.runtime.platform

import androidx.compose.runtime.Composable
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.util.DisplayFailure

private object DesktopBuildInfoResourceAnchor

fun desktopVersionName(): String =
    System.getProperty("zhihu.version")?.takeIf { it.isNotBlank() }
        ?: DesktopBuildInfoResourceAnchor::class.java
            .getResourceAsStream("/zhihu-version.txt")
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText().trim() }
            ?.takeIf { it.isNotBlank() }
        ?: throw DisplayFailure("没有找到构建时生成的版本信息 zhihu-version.txt") { ReaderStrings.versionMetadataMissing }

@Composable
actual fun rememberHomeIsDebuggable(): Boolean = true

@Composable
actual fun rememberAppVersionInfo(): String = desktopVersionName()
