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

package com.github.zly2006.zhihu.viewmodel.local

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update

@Dao
interface LocalContentDao {
    // CrawlingTask 相关操作
    @Query("SELECT * FROM crawling_tasks WHERE status = :status ORDER BY priority DESC, createdAt ASC")
    suspend fun getTasksByStatus(status: CrawlingStatus): List<CrawlingTask>

    @Query("SELECT COUNT(*) FROM crawling_tasks WHERE reason = :reason AND status = :status")
    suspend fun getTaskCountByReasonAndStatus(reason: CrawlingReason, status: CrawlingStatus): Int

    @Insert
    suspend fun insertTasks(tasks: List<CrawlingTask>)

    @Update
    suspend fun updateTask(task: CrawlingTask)

    @Query("DELETE FROM crawling_tasks WHERE status = :status AND createdAt < :before")
    suspend fun cleanupOldTasks(status: CrawlingStatus, before: Long)

    // CrawlingResult 相关操作
    @Query("SELECT * FROM crawling_results WHERE reason = :reason ORDER BY score DESC, createdAt DESC")
    suspend fun getResultsByReason(reason: CrawlingReason): List<CrawlingResult>

    @Query("SELECT * FROM crawling_results ORDER BY createdAt DESC LIMIT :limit")
    suspend fun getRecentResults(limit: Int): List<CrawlingResult>

    @Query("SELECT COUNT(*) FROM crawling_results WHERE reason = :reason")
    suspend fun getResultCountByReason(reason: CrawlingReason): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertResults(results: List<CrawlingResult>)

    @Query("DELETE FROM crawling_results WHERE createdAt < :before")
    suspend fun cleanupOldResults(before: Long)

    // LocalFeed 相关操作
    @Query("SELECT * FROM local_feeds WHERE id = :feedId LIMIT 1")
    suspend fun getFeedById(feedId: String): LocalFeed?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeed(feed: LocalFeed)

    @Query("UPDATE local_feeds SET userFeedback = :feedback WHERE id = :feedId")
    suspend fun updateFeedFeedback(feedId: String, feedback: Double)

    @Query("DELETE FROM local_feeds WHERE createdAt < :before")
    suspend fun cleanupOldFeeds(before: Long)

    // UserBehavior 相关操作
    @Insert
    suspend fun insertBehavior(behavior: UserBehavior)

    @Query("SELECT * FROM user_behaviors WHERE action = :action AND timestamp > :since")
    suspend fun getBehaviorsByActionSince(action: String, since: Long): List<UserBehavior>

    @Query("SELECT * FROM user_behaviors WHERE timestamp > :since")
    suspend fun getBehaviorsSince(since: Long): List<UserBehavior>

    @Query("SELECT contentId, COUNT(*) as count FROM user_behaviors WHERE action = 'like' GROUP BY contentId ORDER BY count DESC LIMIT :limit")
    suspend fun getMostLikedContent(limit: Int): List<ContentLikeCount>

    @Query("DELETE FROM user_behaviors WHERE timestamp < :before")
    suspend fun cleanupOldBehaviors(before: Long)
}

data class ContentLikeCount(
    val contentId: String,
    val count: Int,
)
