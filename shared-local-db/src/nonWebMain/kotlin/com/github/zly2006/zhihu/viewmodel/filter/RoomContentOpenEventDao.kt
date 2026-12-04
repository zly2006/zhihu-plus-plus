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

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction

@Dao
interface RoomContentOpenEventDao : ContentOpenEventDao {
    @Insert(entity = OpenEventRow::class)
    override suspend fun insert(event: ContentOpenEvent): Long

    @Query("SELECT * FROM remote_history_progress WHERE accountId = :accountId")
    suspend fun getRemoteHistoryProgress(accountId: String): RemoteHistoryProgress?

    @Insert(entity = RemoteHistoryProgressRow::class, onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveRemoteHistoryProgress(progress: RemoteHistoryProgress)

    @Transaction
    override suspend fun beginRemoteHistorySync(accountId: String, now: Long): RemoteHistoryProgress? {
        require(accountId.isNotBlank())
        val previous = getRemoteHistoryProgress(accountId)
        val next = if (previous == null) RemoteHistoryProgress(accountId, attemptedAt = now, generation = 1) else previous.nextAttempt(now) ?: return null
        saveRemoteHistoryProgress(next)
        return next
    }

    @Transaction
    override suspend fun commitRemoteHistoryPage(accountId: String, generation: Long, events: List<ContentOpenEvent>, completedReadTime: Long?): Boolean {
        val progress = getRemoteHistoryProgress(accountId)?.takeIf { it.generation == generation } ?: return false
        require(events.all { it.openFrom == "remote_sync" })
        val known = getRemotelySyncedContentKeysByKeys(events.map { "${it.contentType}:${it.contentId}" }).toMutableSet()
        events.forEach { if (known.add("${it.contentType}:${it.contentId}")) insert(it) }
        if (completedReadTime != null) saveRemoteHistoryProgress(progress.copy(readTime = maxOf(progress.readTime, completedReadTime)))
        return true
    }

    @Query(
        """
        SELECT DISTINCT contentType || ':' || contentId
        FROM ${ContentOpenEvent.TABLE_NAME}
        WHERE contentType = :type AND contentId IN (:ids)
        """,
    )
    override suspend fun getOpenedContentKeys(type: String, ids: List<String>): List<String>

    @Query(
        """
        SELECT DISTINCT contentType || ':' || contentId
        FROM ${ContentOpenEvent.TABLE_NAME}
        WHERE contentType = :type AND contentId IN (:ids) AND openFrom = 'remote_sync'
        """,
    )
    override suspend fun getRemotelySyncedContentKeys(type: String, ids: List<String>): List<String>
}
