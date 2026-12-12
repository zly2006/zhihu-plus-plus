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
import androidx.room3.Query
import androidx.room3.Transaction

private const val OVEREXPOSED = "viewCount > :maxCount AND hasInteraction = 0"

@Dao
interface RoomContentFilterDao : ContentFilterDao {
    @Insert(entity = ViewRow::class)
    suspend fun insertView(record: ContentViewRecord)

    @Query("UPDATE ${ContentViewRecord.TABLE_NAME} SET viewCount = viewCount + 1, lastViewTime = :currentTime WHERE id = :id")
    suspend fun incrementViewCount(id: String, currentTime: Long): Int

    @Transaction
    override suspend fun recordView(record: ContentViewRecord) {
        if (incrementViewCount(record.id, record.lastViewTime) == 0) insertView(record)
    }

    @Query("UPDATE ${ContentViewRecord.TABLE_NAME} SET hasInteraction = 1, lastInteractionTime = :currentTime WHERE id = :id")
    override suspend fun markAsInteracted(id: String, currentTime: Long)

    @Query("SELECT id FROM ${ContentViewRecord.TABLE_NAME} WHERE id IN (:ids) AND $OVEREXPOSED")
    override suspend fun getFilteredContentIds(ids: List<String>, maxCount: Int): List<String>

    @Query("SELECT COUNT(*) AS totalRecords, COUNT(CASE WHEN $OVEREXPOSED THEN 1 END) AS filteredCount FROM ${ContentViewRecord.TABLE_NAME}")
    override suspend fun loadFilterStats(maxCount: Int): ContentFilterStats

    @Query("DELETE FROM ${ContentViewRecord.TABLE_NAME} WHERE firstViewTime < :cutoffTime")
    override suspend fun deleteViewsBefore(cutoffTime: Long)

    @Query("DELETE FROM ${ContentViewRecord.TABLE_NAME}")
    override suspend fun clearAllRecords()
}
