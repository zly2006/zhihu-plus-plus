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

package com.github.zly2006.zhihu.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 一次导航访问的阅读位置和开阅记录；账号模型重建不会成为第二次访问。 */
class ArticleVisitState : ViewModel() {
    var scrollY by mutableIntStateOf(0)
    var scrollSynchronized by mutableStateOf(true)
    private val recording = Mutex()
    private var recordedOpen = false

    /** 缓存呈现和详情重载共享一次记录；失败或取消不占用重试机会。 */
    internal suspend fun recordOpen(block: suspend () -> Unit) = recording.withLock {
        if (recordedOpen) return@withLock
        block()
        recordedOpen = true
    }
}
