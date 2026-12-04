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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.merge

/** 使用窗口生命周期区分页面覆盖与窗口失焦。 */
val LocalNavHostLifecycleOwner = compositionLocalOf<LifecycleOwner?> { null }

/** 窗口活跃时按条目 RESUMED 状态显示；失焦时保留浮层，避免中断选图和权限回调。 */
@Composable
fun rememberNavEntryOnTop(): Boolean {
    val host = LocalNavHostLifecycleOwner.current?.lifecycle ?: return true
    val entry = LocalLifecycleOwner.current.lifecycle
    val onTop = remember(entry, host) {
        mutableStateOf(host.currentState != Lifecycle.State.RESUMED || entry.currentState == Lifecycle.State.RESUMED)
    }
    LaunchedEffect(entry, host) {
        merge(entry.currentStateFlow, host.currentStateFlow).collect {
            if (host.currentState == Lifecycle.State.RESUMED) {
                onTop.value = entry.currentState == Lifecycle.State.RESUMED
            }
        }
    }
    return onTop.value
}
