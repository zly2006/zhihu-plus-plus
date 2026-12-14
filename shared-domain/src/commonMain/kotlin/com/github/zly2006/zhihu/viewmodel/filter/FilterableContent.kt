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

import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedContentIdentity
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.data.questionAuthor
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** 原因字段是已持久化的应用格式。只解释已知前缀，保留名称、关键词和未知格式。 */
val BlockedFeedRecord.displayBlockedReason: String
    get() = when (blockedReason) {
        "已读过且未关注作者" -> {
            DomainStrings.blockedReadUnfollowed
        }

        "多次展示但未互动" -> {
            DomainStrings.blockedRepeatedExposure
        }

        "低质量推荐" -> {
            DomainStrings.blockedLowQualityFeed
        }

        "关键词屏蔽" -> {
            DomainStrings.blockedByKeyword
        }

        "知乎盐选付费内容" -> {
            DomainStrings.blockedPaidContent
        }

        "知乎广告平台内容" -> {
            DomainStrings.blockedAdPlatform
        }

        "知乎学堂内容" -> {
            DomainStrings.blockedSchool
        }

        "微信公众号文章" -> {
            DomainStrings.blockedWechat
        }

        else -> {
            when {
                blockedReason.startsWith("屏蔽作者：") -> DomainStrings.blockedAuthor(blockedReason.removePrefix("屏蔽作者："))
                blockedReason.startsWith("屏蔽提问者：") -> DomainStrings.blockedQuestionAuthor(blockedReason.removePrefix("屏蔽提问者："))
                blockedReason.startsWith("NLP语义屏蔽：") -> DomainStrings.blockedSemantic(blockedReason.removePrefix("NLP语义屏蔽："))
                blockedReason.startsWith("屏蔽主题：") -> DomainStrings.blockedTopic(blockedReason.removePrefix("屏蔽主题："))
                else -> blockedReason
            }
        }
    }

suspend fun saveBlockedFeedRecords(
    dao: BlockedFeedRecordDao,
    blocked: List<Pair<FilterableContent, String>>,
) {
    blocked.forEach { (content, reason) ->
        dao.insert(
            BlockedFeedRecord(
                title = content.title,
                questionId = content.questionId,
                authorName = content.authorName,
                authorId = content.authorId,
                url = content.url,
                content = content.content,
                blockedReason = reason,
                navDestinationJson = content.destination?.let { feedFilterRecordJson.encodeToString<NavDestination>(it) },
                feedJson = content.feed?.let { feedFilterRecordJson.encodeToString<Feed>(it) },
            ),
        )
    }
    dao.maintainLimit()
}

/**
 * 常见内容身份类型。
 * 用于 feed 过滤、内容打开记录和导航查询，不属于 Android 平台语义。
 */
object ContentType {
    const val ANSWER = "answer"
    const val ARTICLE = "article"
    const val QUESTION = "question"
    const val TOPIC = "topic"
    const val COLUMN = "column"
    const val VIDEO = "video"
    const val PIN = "pin"
}

/**
 * 从 feed item 提炼出的内容快照。
 * 这个结构只在 feed 过滤流水线内部流转，用来承接关键词、NLP、作者、主题等内容级规则。
 */
data class FilterableContent(
    val title: String,
    val summary: String?,
    val content: String?,
    val authorName: String?,
    val authorId: String?,
    val contentId: String,
    val contentType: String,
    val raw: DataHolder.Content,
    val isFollowing: Boolean = false,
    val questionId: Long? = null,
    val url: String? = null,
    val feed: Feed? = null,
    val destination: NavDestination? = null,
    val questionAuthorName: String? = null,
    val questionAuthorId: String? = null,
    val source: Feed.Target? = null,
)

/** 回答卡片的标题属于问题，不能按卡片类型把全部文本分给回答规则。 */
fun FilterableContent.keywordTexts(scope: KeywordScope): List<String?> = when (scope) {
    KeywordScope.ALL -> {
        listOf(title, summary, content)
    }

    KeywordScope.QUESTION -> {
        when {
            raw is DataHolder.Answer -> listOf(title, raw.question.title, (source as? Feed.AnswerTarget)?.question?.detail)
            raw is DataHolder.Question -> listOf(title, raw.title, raw.detail)
            source is Feed.AnswerTarget -> listOf(title, source.question.title, source.question.detail)
            source is Feed.QuestionTarget -> listOf(title, source.title, source.detail)
            contentType == ContentType.ANSWER -> listOf(title)
            contentType == ContentType.QUESTION -> listOf(title)
            else -> emptyList()
        }.distinct()
    }

    KeywordScope.ANSWER -> {
        if (raw is DataHolder.Answer || source is Feed.AnswerTarget || contentType == ContentType.ANSWER) {
            listOf(
                summary,
                content,
                (raw as? DataHolder.Answer)?.excerpt,
                (raw as? DataHolder.Answer)?.content,
                (source as? Feed.AnswerTarget)?.excerpt,
                (source as? Feed.AnswerTarget)?.content,
            ).distinct()
        } else {
            emptyList()
        }
    }
}

fun FeedDisplayItem.resolveContentIdentity(): FeedContentIdentity =
    contentIdentity ?: FeedContentIdentity("unknown", stableKey)

fun FeedDisplayItem.toFilterableContent(
    identity: FeedContentIdentity,
    rawContent: DataHolder.Content,
): FilterableContent = FilterableContent(
    title = title.ifBlank { feed?.target?.title.orEmpty() },
    summary = summary,
    content = when (rawContent) {
        is DataHolder.Answer -> {
            rawContent.content
        }

        is DataHolder.Article -> {
            rawContent.content
        }

        is DataHolder.Pin -> {
            rawContent.contentHtml
        }

        else -> {
            when (val target = feed?.target) {
                is Feed.AnswerTarget -> target.content.takeIf(String::isNotBlank)
                is Feed.ArticleTarget -> target.content.takeIf(String::isNotBlank)
                is Feed.QuestionTarget -> target.detail.takeIf(String::isNotBlank)
                is Feed.PinTarget -> target.contentHtml.takeIf(String::isNotBlank)
                else -> null
            }
        }
    } ?: content.takeUnless { isQualityFiltered && qualityFilterReason == null } ?: summary,
    authorName = authorName ?: rawContent.filterAuthor?.name ?: feed?.target?.author?.name,
    authorId = filterFacts?.authorId ?: feed?.target?.author?.id ?: rawContent.filterAuthor?.id,
    contentId = identity.id,
    contentType = identity.type,
    raw = rawContent,
    source = feed?.target,
    isFollowing = filterFacts?.authorIsFollowing ?: feed?.target?.author?.isFollowing ?: rawContent.filterAuthor?.isFollowing ?: false,
    questionId = (rawContent as? DataHolder.Answer)?.question?.id ?: (feed?.target as? Feed.AnswerTarget)?.question?.id,
    questionAuthorName = feed?.target?.questionAuthor?.name ?: when (rawContent) {
        is DataHolder.Answer -> rawContent.question.author?.name
        is DataHolder.Question -> rawContent.author.name
        else -> null
    },
    questionAuthorId = feed?.target?.questionAuthor?.id ?: when (rawContent) {
        is DataHolder.Answer -> rawContent.question.author?.id
        is DataHolder.Question -> rawContent.author.id
        else -> null
    },
    url = feed?.target?.url,
    feed = feed,
    destination = navDestination,
)

/** 从内容实体中提取主题 ID 列表，供 feed 过滤阶段的主题规则使用。 */
fun extractTopicIds(raw: DataHolder.Content): List<String>? = when (raw) {
    is DataHolder.Answer -> raw.question.topics.map { it.id }
    is DataHolder.Question -> raw.topics.map { it.id }
    is DataHolder.Article -> raw.topics?.map { it.id }
    is DataHolder.Pin -> raw.topics?.map { it.id }
    else -> null
}

internal val DataHolder.Content.filterAuthor: DataHolder.Author?
    get() = when (this) {
        is DataHolder.Answer -> this.author
        is DataHolder.Article -> this.author
        is DataHolder.Pin -> this.author
        is DataHolder.Question -> this.author
        else -> null
    }

private val feedFilterRecordJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
}
