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

package com.github.zly2006.zhihu.ui.article

import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.reading.ReadingContentType
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.ReadingQueueSourceRegistry
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.coroutines.CancellationException

/** 首页进入的回答优先按问题顺序续读，其他来源只有队列不足时才补量。 */
internal suspend fun articleReadingQueue(
    article: Article,
    readingItem: ReadingQueueItem,
    viewModel: ArticleViewModel,
    limit: Int,
    answerQueueFallbackProvider: (suspend (limit: Int) -> List<Article>)?,
    openedAnswerIds: suspend (List<Long>) -> Set<Long>,
): List<ReadingQueueItem> {
    val useQuestionAnswerOrder = article.type == ArticleType.Answer &&
        article.readingQueueSourceId?.startsWith("home:") == true
    val originQueue = ReadingQueueSourceRegistry.queueStartingAt(
        current = readingItem,
        sourceId = article.readingQueueSourceId.takeUnless { useQuestionAnswerOrder },
        limit = limit,
        openedAnswerIdsProvider = openedAnswerIds,
    )
    return if (
        article.type == ArticleType.Answer &&
        (useQuestionAnswerOrder || originQueue.size < limit) &&
        limit > 1
    ) {
        val fallbackAfterCurrent = try {
            val fallbackArticles = answerQueueFallbackProvider
                ?.invoke(limit - 1)
                ?: viewModel.answerNextIds.map { answerId ->
                    Article(
                        type = ArticleType.Answer,
                        id = answerId,
                        title = viewModel.title,
                    )
                }
            fallbackArticles.map { fallback ->
                ReadingQueueItem(
                    contentType = ReadingContentType.Answer,
                    id = fallback.id,
                    title = fallback.title
                        .takeUnless { it == "loading..." }
                        .orEmpty()
                        .ifBlank { viewModel.title },
                    author = fallback.authorName
                        .takeUnless { it == "loading..." }
                        .orEmpty(),
                    questionId = viewModel.questionId.takeIf { it > 0 },
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.w("ArticleActionsMenu", "Failed to load the remaining reading queue", error)
            emptyList()
        }
        ReadingQueueSourceRegistry.queueStartingAt(
            current = readingItem,
            sourceId = article.readingQueueSourceId.takeUnless { useQuestionAnswerOrder },
            limit = limit,
            fallbackAfterCurrent = fallbackAfterCurrent,
            openedAnswerIdsProvider = openedAnswerIds,
        )
    } else {
        originQueue
    }
}
