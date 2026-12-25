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

import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlin.time.Clock

/**
 * 内容打开事件。
 * 这是内容详情层面的已打开记录，用于回答切换/已读判断，不是 feed 曝光记录。
 */
@Entity(
    tableName = ContentOpenEvent.TABLE_NAME,
    indices = [
        Index(value = ["contentType", "contentId"]),
        Index(value = ["openedAt"]),
    ],
)
data class ContentOpenEvent(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val contentType: String,
    val contentId: String,
    val questionId: Long? = null,
    val openFrom: String,
    val openedAt: Long = currentEpochMillis(),
) {
    companion object {
        const val TABLE_NAME = "content_open_events"
    }
}

private fun currentEpochMillis(): Long = Clock.System.now().toEpochMilliseconds()
