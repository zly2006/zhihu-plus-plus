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

import androidx.compose.foundation.lazy.LazyListState

/** 双击直接刷新；单击在顶部刷新，否则滚回顶部。触发次数由各页面按自己的活跃期消费。 */
suspend fun LazyListState.handleTabReselect(triggerDelta: Int, refresh: () -> Unit) {
    if (triggerDelta <= 0) return
    if (triggerDelta >= 2 || (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0)) {
        refresh()
    } else {
        animateScrollToItem(0)
    }
}
