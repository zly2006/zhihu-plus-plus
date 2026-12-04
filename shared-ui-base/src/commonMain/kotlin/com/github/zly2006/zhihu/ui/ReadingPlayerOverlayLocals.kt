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

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.ui.navigation.LocalAppNavEntry

val LocalReadingPlayerOverlayPadding = staticCompositionLocalOf { 0.dp }

val LocalReadingPlayerBottomBarHeightReaders = staticCompositionLocalOf<MutableMap<String, () -> Dp>?> { null }

/** 按访问实例提供实测底栏高度的读取，不复制随滚动变化的布局状态。 */
@Composable
fun ReadingPlayerBottomBarHeightEffect(height: () -> Dp) {
    val readers = LocalReadingPlayerBottomBarHeightReaders.current ?: return
    val entryId = LocalAppNavEntry.current?.id ?: return
    val currentHeight by rememberUpdatedState(height)
    val reader = remember { { currentHeight() } }
    DisposableEffect(readers, entryId) {
        readers[entryId] = reader
        onDispose {
            if (readers[entryId] === reader) readers.remove(entryId)
        }
    }
}
