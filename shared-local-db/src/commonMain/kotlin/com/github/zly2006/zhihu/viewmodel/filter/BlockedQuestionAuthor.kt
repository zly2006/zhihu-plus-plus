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
import androidx.room3.PrimaryKey
import kotlin.time.Clock

@Entity(tableName = BlockedQuestionAuthor.TABLE_NAME)
data class BlockedQuestionAuthor(
    @PrimaryKey val userId: String,
    val userName: String,
    val urlToken: String? = null,
    val avatarUrl: String? = null,
    val createdTime: Long = currentEpochMillis(),
) {
    companion object {
        const val TABLE_NAME = "blocked_question_authors"
    }
}

private fun currentEpochMillis(): Long = Clock.System.now().toEpochMilliseconds()
