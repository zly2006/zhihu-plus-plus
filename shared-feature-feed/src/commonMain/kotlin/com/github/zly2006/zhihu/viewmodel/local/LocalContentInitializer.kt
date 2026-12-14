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

import com.github.zly2006.zhihu.navigation.zhihuQuestionFeedsUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** 没有点赞过的问题时不创建空任务；普通推荐由 Trending 独立负责。 */
internal fun questionTasks(contentIds: List<String>, limit: Int): List<CrawlingTask> = contentIds
    .asSequence()
    .mapNotNull(::extractQuestionIdFromContentId)
    .distinct()
    .take(limit)
    .map { questionId ->
        CrawlingTask(
            url = zhihuQuestionFeedsUrl(questionId, limit = 20),
            reason = CrawlingReason.UpvotedQuestion,
            priority = 6,
        )
    }.toList()

class LocalContentInitializer(
    private val dao: LocalContentDao,
) {
    suspend fun initializeIfNeeded() {
        withContext(Dispatchers.Default) {
            val isInitialized = checkDatabaseHasSufficientData()
            if (!isInitialized) {
                initializeFromHistory()
            } else {
                ensureSufficientTasks()
            }
        }
    }

    private suspend fun checkDatabaseHasSufficientData(): Boolean {
        val minDataPerReason = 2

        return CrawlingReason.entries.all { reason ->
            if (reason == CrawlingReason.UpvotedQuestion) return@all true
            val pendingTasks = dao.getTaskCountByReasonAndStatus(reason, CrawlingStatus.NotStarted)
            val completedResults = dao.getResultCountByReason(reason)
            (pendingTasks + completedResults) >= minDataPerReason
        }
    }

    private suspend fun initializeFromHistory() {
        val tasks = mutableListOf<CrawlingTask>()

        repeat(3) { index ->
            tasks.add(
                CrawlingTask(
                    url = zhihuFollowingRecommendUrl(offset = index * 10),
                    reason = CrawlingReason.Following,
                    priority = 8,
                ),
            )
        }

        repeat(3) { index ->
            tasks.add(
                CrawlingTask(
                    url = zhihuTopstoryRecommendUrl(limit = 20, offset = index * 20),
                    reason = CrawlingReason.Trending,
                    priority = 7,
                ),
            )
        }

        val recentLikes = dao.getBehaviorsByActionSince(
            "like",
            Clock.System.now().toEpochMilliseconds() - 30 * 24 * 60 * 60 * 1000L,
        )
        tasks += questionTasks(recentLikes.map { it.contentId }, limit = 5)

        repeat(2) { index ->
            tasks.add(
                CrawlingTask(
                    url = zhihuFollowingUpvoteRecommendUrl(limit = 20, offset = index * 20),
                    reason = CrawlingReason.FollowingUpvote,
                    priority = 5,
                ),
            )
        }

        repeat(2) { index ->
            tasks.add(
                CrawlingTask(
                    url = zhihuTopstoryRecommendUrl(limit = 15, offset = index * 15),
                    reason = CrawlingReason.CollaborativeFiltering,
                    priority = 4,
                ),
            )
        }

        if (tasks.isNotEmpty()) {
            dao.insertTasks(tasks)
        }
    }

    private suspend fun ensureSufficientTasks() {
        val minTasksPerReason = 3
        val tasks = mutableListOf<CrawlingTask>()

        CrawlingReason.entries.forEach { reason ->
            val pendingCount = dao.getTaskCountByReasonAndStatus(reason, CrawlingStatus.NotStarted)
            val completedCount = dao.getResultCountByReason(reason)

            if (pendingCount < minTasksPerReason && completedCount < 10) {
                val additionalTasks = when (reason) {
                    CrawlingReason.Following -> {
                        (0 until (minTasksPerReason - pendingCount)).map { index ->
                            CrawlingTask(
                                url = zhihuFollowingRecommendUrl(offset = index * 10),
                                reason = CrawlingReason.Following,
                                priority = 8,
                            )
                        }
                    }

                    CrawlingReason.Trending -> {
                        (0 until (minTasksPerReason - pendingCount)).map { index ->
                            CrawlingTask(
                                url = zhihuTopstoryRecommendUrl(limit = 20, offset = index * 20),
                                reason = CrawlingReason.Trending,
                                priority = 7,
                            )
                        }
                    }

                    CrawlingReason.UpvotedQuestion -> {
                        val count = minTasksPerReason - pendingCount
                        questionTasks(dao.getMostLikedContent(minTasksPerReason).map { it.contentId }, count)
                    }

                    CrawlingReason.FollowingUpvote -> {
                        (0 until (minTasksPerReason - pendingCount)).map { index ->
                            CrawlingTask(
                                url = zhihuFollowingUpvoteRecommendUrl(limit = 20, offset = index * 20),
                                reason = CrawlingReason.FollowingUpvote,
                                priority = 5,
                            )
                        }
                    }

                    CrawlingReason.CollaborativeFiltering -> {
                        (0 until (minTasksPerReason - pendingCount)).map { index ->
                            CrawlingTask(
                                url = zhihuTopstoryRecommendUrl(limit = 15, offset = index * 15),
                                reason = CrawlingReason.CollaborativeFiltering,
                                priority = 4,
                            )
                        }
                    }
                }
                tasks.addAll(additionalTasks)
            }
        }

        if (tasks.isNotEmpty()) {
            dao.insertTasks(tasks)
        }
    }
}
