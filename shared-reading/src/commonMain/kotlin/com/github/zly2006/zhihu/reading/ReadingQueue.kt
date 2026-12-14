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

package com.github.zly2006.zhihu.reading

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.ReadingStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import kotlinx.serialization.Serializable

private const val MAX_REGISTERED_READING_SOURCES = 32

@Serializable
data class ReadingQueueItem(
    val contentType: ReadingContentType,
    val id: Long,
    val title: String = "",
    val author: String = "",
    val questionId: Long? = null,
    val bodyHtml: String? = null,
    val publishedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val voteUpCount: Int = -1,
    val commentCount: Int = -1,
) {
    val key: String
        get() = "${contentType.name}:$id"

    val displayTitle: String
        get() = title
            .cleanReadingMetadata()
            .takeIf(String::isNotBlank)
            ?: when (contentType) {
                ReadingContentType.Pin -> author.takeIf(String::isNotBlank)?.let(ReadingStrings::pinByAuthor) ?: contentType.displayName
                else -> contentType.displayName
            }

    fun withoutBody(): ReadingQueueItem = if (bodyHtml == null) this else copy(bodyHtml = null)

    fun toDestination(sourceId: String? = null): NavDestination = when (contentType) {
        ReadingContentType.Answer -> {
            Article(
                title = title,
                type = ArticleType.Answer,
                id = id,
                authorName = author,
                readingQueueSourceId = sourceId,
            )
        }

        ReadingContentType.Article -> {
            Article(
                title = title,
                type = ArticleType.Article,
                id = id,
                authorName = author,
                readingQueueSourceId = sourceId,
            )
        }

        ReadingContentType.Pin -> {
            Pin(
                id = id,
                authorName = author,
                readingQueueSourceId = sourceId,
            )
        }

        ReadingContentType.Question -> {
            Question(
                questionId = id,
                title = title,
                readingQueueSourceId = sourceId,
            )
        }
    }
}

object ReadingQueueSourceRegistry {
    private val sources = LinkedHashMap<String, List<ReadingQueueItem>>()

    internal fun register(
        sourceId: String,
        items: Sequence<ReadingQueueItem>,
    ) {
        val normalizedItems = items
            .distinctBy(ReadingQueueItem::key)
            .map(ReadingQueueItem::withoutBody)
            .toList()
        if (normalizedItems.isEmpty()) {
            sources.remove(sourceId)
            return
        }
        if (sources[sourceId] == normalizedItems) return

        sources.remove(sourceId)
        sources[sourceId] = normalizedItems
        while (sources.size > MAX_REGISTERED_READING_SOURCES) {
            val oldestSourceId = sources.keys.first()
            sources.remove(oldestSourceId)
        }
    }

    suspend fun queueStartingAt(
        current: ReadingQueueItem,
        sourceId: String?,
        limit: Int,
        fallbackAfterCurrent: List<ReadingQueueItem> = emptyList(),
        openedAnswerIdsProvider: suspend (List<Long>) -> Set<Long>,
    ): List<ReadingQueueItem> {
        val safeLimit = limit.coerceIn(1, MAX_READING_QUEUE_SIZE)
        val source = sourceId?.let(sources::get)
        val currentIndex = source?.indexOfFirst { it.key == current.key } ?: -1
        val sourceQueue = if (source == null || currentIndex < 0) {
            listOf(current)
        } else {
            source
                .asSequence()
                .drop(currentIndex)
                // 多取一些候选，跳过已读回答后仍能填满请求的队列长度。
                .take(MAX_READING_QUEUE_SIZE)
                .map { item -> if (item.key == current.key) current else item }
                .toList()
        }

        val candidateAnswerIds = buildList {
            addAll(sourceQueue.drop(1))
            addAll(fallbackAfterCurrent)
        }.asSequence()
            .filter { it.contentType == ReadingContentType.Answer }
            .map(ReadingQueueItem::id)
            .distinct()
            .toList()
        val openedAnswerIds = openedAnswerIdsProvider(candidateAnswerIds)

        val filteredSourceQueue = sourceQueue.filter { item ->
            item.key == current.key ||
                item.contentType != ReadingContentType.Answer ||
                item.id !in openedAnswerIds
        }
        if (fallbackAfterCurrent.isEmpty()) {
            return filteredSourceQueue.take(safeLimit)
        }

        val filteredFallbackQueue = fallbackAfterCurrent
            .asSequence()
            .distinctBy(ReadingQueueItem::key)
            .filter { item ->
                item.contentType != ReadingContentType.Answer || item.id !in openedAnswerIds
            }.toList()
        if (source == null || currentIndex < 0) {
            return (filteredSourceQueue + filteredFallbackQueue)
                .distinctBy(ReadingQueueItem::key)
                .take(safeLimit)
        }
        val sourceContinuationKeys = filteredSourceQueue.drop(1).map(ReadingQueueItem::key)
        if (
            sourceContinuationKeys.isNotEmpty() &&
            filteredFallbackQueue.take(sourceContinuationKeys.size).map(ReadingQueueItem::key) != sourceContinuationKeys
        ) {
            return filteredSourceQueue.take(safeLimit)
        }

        return (filteredSourceQueue + filteredFallbackQueue)
            .distinctBy(ReadingQueueItem::key)
            .take(safeLimit)
    }
}

@Composable
fun RegisterReadingQueueSource(
    sourceId: String,
    items: List<FeedDisplayItem>,
) {
    RegisterReadingQueueSource(sourceId, items) { it }
}

@Composable
fun <T> RegisterReadingQueueSource(sourceId: String, items: List<T>, displayItem: (T) -> FeedDisplayItem?) {
    SideEffect(sourceId, items, displayItem) {
        val queue = items
            .asSequence()
            .mapNotNull(displayItem)
            .filterNot { it.isFiltered }
            .mapNotNull(FeedDisplayItem::toReadingQueueItem)
        ReadingQueueSourceRegistry.register(sourceId, queue)
    }
}

fun FeedDisplayItem.toReadingQueueItem(): ReadingQueueItem? {
    val destination = navDestination ?: return null
    return raw?.toReadingQueueItem(destination)
        ?: feed?.target?.toReadingQueueItem()
        ?: when (destination) {
            is Article -> {
                ReadingQueueItem(
                    contentType = when (destination.type) {
                        ArticleType.Answer -> ReadingContentType.Answer
                        ArticleType.Article -> ReadingContentType.Article
                    },
                    id = destination.id,
                    title = title.cleanReadingMetadata().ifBlank { destination.title.cleanReadingMetadata() },
                    author = authorName.cleanReadingMetadata().ifBlank { destination.authorName.cleanReadingMetadata() },
                )
            }

            is Pin -> {
                ReadingQueueItem(
                    contentType = ReadingContentType.Pin,
                    id = destination.id,
                    author = authorName.cleanReadingMetadata().ifBlank { destination.authorName.cleanReadingMetadata() },
                )
            }

            is Question -> {
                ReadingQueueItem(
                    contentType = ReadingContentType.Question,
                    id = destination.questionId,
                    title = title.cleanReadingMetadata().ifBlank { destination.title.cleanReadingMetadata() },
                )
            }

            else -> {
                null
            }
        }
}

private fun Feed.Target.toReadingQueueItem(): ReadingQueueItem? = when (this) {
    is Feed.AnswerTarget -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Answer,
            id = id,
            title = question.title,
            author = author?.name.orEmpty(),
            questionId = question.id,
            bodyHtml = content.takeIf(String::isNotBlank),
            publishedAt = createdTime,
            updatedAt = updatedTime,
            voteUpCount = voteupCount,
            commentCount = commentCount,
        )
    }

    is Feed.ArticleTarget -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Article,
            id = id,
            title = title,
            author = author.name,
            bodyHtml = content.takeIf(String::isNotBlank),
            publishedAt = created,
            updatedAt = updated,
            voteUpCount = voteupCount,
            commentCount = commentCount,
        )
    }

    is Feed.PinTarget -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Pin,
            id = id,
            author = author.name,
            bodyHtml = contentHtml.takeIf(String::isNotBlank),
            publishedAt = created,
            updatedAt = updated,
            voteUpCount = likeCount,
            commentCount = commentCount,
        )
    }

    is Feed.QuestionTarget -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Question,
            id = id,
            title = title,
            bodyHtml = detail.takeIf(String::isNotBlank),
            publishedAt = created,
            updatedAt = updatedTime,
            commentCount = commentCount,
        )
    }

    else -> {
        null
    }
}

fun DataHolder.Content.toReadingQueueItem(destination: NavDestination): ReadingQueueItem? = when (this) {
    is DataHolder.Answer -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Answer,
            id = id,
            title = question.title,
            author = author.name,
            questionId = question.id,
            bodyHtml = content,
            publishedAt = createdTime,
            updatedAt = updatedTime,
            voteUpCount = voteupCount,
            commentCount = commentCount,
        )
    }

    is DataHolder.Article -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Article,
            id = id,
            title = title,
            author = author.name,
            bodyHtml = content,
            publishedAt = created,
            updatedAt = updated,
            voteUpCount = voteupCount,
            commentCount = commentCount,
        )
    }

    is DataHolder.Pin -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Pin,
            id = id.toLongOrNull() ?: (destination as? Pin)?.id ?: return null,
            author = author.name,
            bodyHtml = contentHtml.ifBlank {
                content
                    .filterIsInstance<DataHolder.Pin.ContentText>()
                    .joinToString("\n") { item -> item.content }
            },
            publishedAt = created,
            updatedAt = updated,
            voteUpCount = likeCount,
            commentCount = commentCount,
        )
    }

    is DataHolder.Question -> {
        ReadingQueueItem(
            contentType = ReadingContentType.Question,
            id = id,
            title = title,
            author = author.name,
            bodyHtml = detail,
            publishedAt = created,
            updatedAt = updatedTime,
            voteUpCount = voteupCount,
            commentCount = commentCount,
        )
    }

    else -> {
        null
    }
}
