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

package com.github.zly2006.zhihu.viewmodel.filter

import kotlinx.serialization.Serializable

/** 同一历史数据库内按账号保存进度；已读事件仍由设备共享，不随普通设置备份。 */
@Serializable
data class RemoteHistoryProgress(
    val accountId: String,
    val readTime: Long = 0,
    val attemptedAt: Long,
    val generation: Long,
) {
    fun nextAttempt(now: Long): RemoteHistoryProgress? {
        if (now >= attemptedAt && now - attemptedAt < 60_000L) return null
        check(generation < Long.MAX_VALUE) { "Remote history generation exhausted" }
        return copy(attemptedAt = now, generation = generation + 1)
    }
}
