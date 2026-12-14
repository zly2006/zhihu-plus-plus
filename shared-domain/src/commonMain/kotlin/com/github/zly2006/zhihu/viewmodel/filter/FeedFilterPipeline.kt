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

import com.github.zly2006.zhihu.data.AdvertisementFeed
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.data.target
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.platform.platformKeywordSemanticMatcher
import com.github.zly2006.zhihu.viewmodel.FeedDisplaySettings
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.map

class ForegroundReadFilterPipeline(
    private val settings: FeedFilterSettings,
    database: ContentFilterDatabase,
) {
    private val contentFilterManager = ContentFilterManager(database.contentFilterDao())
    private val contentOpenEventDao = database.contentOpenEventDao()
    private val blockedFeedRecordDao = database.blockedFeedRecordDao()

    suspend fun filter(items: List<FeedDisplayItem>): List<FeedDisplayItem> {
        if (settings.reverseBlock || !settings.enableContentFilter) {
            return items
        }

        val itemIdentityPairs = items.map { item -> item to item.resolveContentIdentity() }
        val keys = itemIdentityPairs.map { (_, identity) -> identity.key }
        val overexposed = contentFilterManager.overexposedIds(keys)
        val opened = contentOpenEventDao.getOpenedContentKeysByKeys(keys).toSet()

        val keptItems = mutableListOf<FeedDisplayItem>()
        val blockedItems = mutableListOf<Pair<FilterableContent, String>>()

        itemIdentityPairs.forEachIndexed { index, (item, identity) ->
            val isFollowing = item.filterFacts?.authorIsFollowing ?: item.feed
                ?.target
                ?.author
                ?.isFollowing ?: item.raw?.filterAuthor?.isFollowing ?: false
            val reason = when {
                isFollowing -> null
                keys[index] in opened -> "已读过且未关注作者"
                keys[index] in overexposed -> "多次展示但未互动"
                isLowQualityForegroundFeed(item) -> "低质量推荐"
                else -> null
            }
            if (reason == null) {
                keptItems.add(item)
            } else {
                blockedItems.add(item.toFilterableContent(identity, DataHolder.DummyContent) to reason)
            }
        }

        if (blockedItems.isNotEmpty()) {
            saveBlockedFeedRecords(blockedFeedRecordDao, blockedItems)
        }

        return keptItems
    }
}

private fun isLowQualityForegroundFeed(item: FeedDisplayItem): Boolean =
    item.details.contains("小时前") ||
        item.details.contains("分钟前") ||
        item.details.contains("浏览")

data class FeedContentFilterResult(
    val kept: List<FilterableContent>,
    val blocked: List<Pair<FilterableContent, String>>,
)

class FeedContentFilterPipeline(
    private val settings: FeedFilterSettings,
    database: ContentFilterDatabase,
    semanticMatcher: KeywordSemanticMatcher? = platformKeywordSemanticMatcher,
    private val rules: FeedFilterRules? = null,
    private val onNlpBlocked: ((Collection<FilterableContent>) -> Unit)? = null,
) {
    private val database = database
    private val blockedKeywordService = semanticMatcher?.takeIf { settings.enableNlpBlocking }?.let {
        BlockedKeywordService(database.blockedContentRecordDao(), it)
    }

    suspend fun filter(contents: List<FilterableContent>): FeedContentFilterResult {
        val blocked = mutableListOf<Pair<FilterableContent, String>>()
        var filteredContents = contents
        val rules = rules ?: readFeedFilterRules(database)

        if (settings.enableUserBlocking) {
            val blockedUserIds = rules.blockedUsers
            val blockedQuestionAuthorIds = rules.blockedQuestionAuthors
            val kept = ArrayList<FilterableContent>(filteredContents.size)
            filteredContents.forEach { content ->
                when {
                    content.authorId in blockedUserIds -> {
                        blocked.add(content to "屏蔽作者：${content.authorName ?: content.authorId}")
                    }

                    content.questionAuthorId in blockedQuestionAuthorIds -> {
                        blocked.add(content to "屏蔽提问者：${content.questionAuthorName ?: content.questionAuthorId}")
                    }

                    else -> {
                        kept.add(content)
                    }
                }
            }
            filteredContents = kept
        }

        if (settings.enableKeywordBlocking) {
            val exactKeywords = rules.keywords.filter { it.getKeywordTypeEnum() == KeywordType.EXACT_MATCH }
            val keywordsByScope = exactKeywords.groupBy { it.getKeywordScopeEnum() }
            val patterns = exactKeywords.filter { it.isRegex }.associateWith { keyword ->
                runCatching {
                    if (keyword.caseSensitive) Regex(keyword.keyword) else Regex(keyword.keyword, RegexOption.IGNORE_CASE)
                }.getOrNull()
            }
            val (kept, removed) = filteredContents.partition { content ->
                keywordsByScope.none { (scope, keywords) ->
                    content.keywordTexts(scope).any { containsBlockedKeyword(it, keywords, patterns) }
                }
            }
            removed.forEach { blocked.add(it to "关键词屏蔽") }
            filteredContents = kept
        }

        if (blockedKeywordService != null && filteredContents.isNotEmpty()) {
            val phrases = rules.keywords
                .filter { it.getKeywordTypeEnum() == KeywordType.NLP_SEMANTIC }
                .groupBy(BlockedKeyword::getKeywordScopeEnum, BlockedKeyword::keyword)
            if (phrases.isNotEmpty()) {
                val (kept, removed) = filteredContents.partition { content ->
                    val matches = blockedKeywordService.matchPhrases(content, phrases, settings.nlpSimilarityThreshold)
                    if (matches.isEmpty()) return@partition true
                    blockedKeywordService.recordBlockedContent(
                        contentId = content.contentId,
                        contentType = content.contentType,
                        title = content.title,
                        excerpt = content.summary.orEmpty(),
                        authorName = content.authorName,
                        authorId = content.authorId,
                        matchedKeywords = matches,
                    )
                    val keywordNames = matches.joinToString("、") { it.keyword }
                    blocked.add(content to "NLP语义屏蔽：$keywordNames")
                    false
                }
                if (removed.isNotEmpty()) onNlpBlocked?.invoke(removed)
                filteredContents = kept
            }
        }

        if (settings.enableTopicBlocking) {
            filteredContents = filteredContents.filter { content ->
                val topicIds = (
                    extractTopicIds(content.raw).orEmpty() + when (val source = content.source) {
                        is Feed.AnswerTarget -> source.question.boundTopicIds.map(Long::toString)
                        is Feed.QuestionTarget -> source.boundTopicIds.map(Long::toString)
                        else -> emptyList()
                    }
                ).distinct()
                val blockedTopicIds = topicIds.filter { it in rules.blockedTopics }
                val kept = blockedTopicIds.size < settings.topicBlockingThreshold
                if (!kept) {
                    val topicName = blockedTopicIds
                        .firstOrNull()
                        ?.let(rules.blockedTopics::get)
                    blocked.add(content to "屏蔽主题：$topicName")
                }
                kept
            }
        }

        return FeedContentFilterResult(filteredContents, blocked)
    }
}

private fun containsBlockedKeyword(
    text: String?,
    keywords: List<BlockedKeyword>,
    patterns: Map<BlockedKeyword, Regex?>,
): Boolean {
    if (text.isNullOrBlank()) return false

    return keywords.any { blockedKeyword ->
        runCatching {
            when {
                blockedKeyword.isRegex -> patterns[blockedKeyword]?.containsMatchIn(text) == true
                blockedKeyword.caseSensitive -> text.contains(blockedKeyword.keyword)
                else -> text.contains(blockedKeyword.keyword, ignoreCase = true)
            }
        }.getOrDefault(false)
    }
}

fun interface ContentDetailProvider {
    suspend fun get(navDestination: NavDestination): DataHolder.Content?
}

class FeedDisplayFilterPipeline(
    private val settings: FeedFilterSettings,
    private val contentDetailProvider: ContentDetailProvider,
    database: ContentFilterDatabase,
    semanticMatcher: KeywordSemanticMatcher? = platformKeywordSemanticMatcher,
    private val displaySettings: FeedDisplaySettings? = null,
    rules: FeedFilterRules? = null,
    onNlpBlocked: ((Collection<FilterableContent>) -> Unit)? = null,
) {
    private val contentFilterPipeline = FeedContentFilterPipeline(settings, database, semanticMatcher, rules, onNlpBlocked)
    private val blockedFeedRecordDao = database.blockedFeedRecordDao()

    suspend fun filter(items: List<FeedDisplayItem>): List<FeedDisplayItem> {
        // feed_advert 没有内容导航，走详情会退回 DummyContent 并漏过滤；在内容规则前分流。
        val contentItems = items.filterNot { it.feed is AdvertisementFeed }.mapNotNull { item ->
            if (displaySettings == null) item else displaySettings.applyQualityFilter(item)
        }

        val itemContentPairs = coroutineScope {
            contentItems
                .map { item ->
                    async {
                        val identity = item.resolveContentIdentity()
                        val follows = item.filterFacts?.authorIsFollowing ?: item.feed
                            ?.target
                            ?.author
                            ?.isFollowing ?: item.raw?.filterAuthor?.isFollowing
                        val rawContent = if (!settings.filterFollowedUserContent && follows == true) item.raw ?: DataHolder.DummyContent else resolveRawContent(item)
                        val hydrated = item.copy(raw = rawContent.takeUnless { it is DataHolder.DummyContent })
                        val checked = if (displaySettings == null) hydrated else displaySettings.applyQualityFilter(hydrated) ?: return@async null
                        checked to checked.toFilterableContent(identity, rawContent)
                    }
                }.awaitAll()
                .filterNotNull()
        }

        val filterableContents = itemContentPairs.map { it.second }.filterNot { !settings.filterFollowedUserContent && it.isFollowing }

        if (settings.reverseBlock) {
            return items.mapNotNull { item ->
                when {
                    item.feed is AdvertisementFeed -> {
                        item
                    }

                    else -> {
                        val content = itemContentPairs.firstOrNull { it.first.stableKey == item.stableKey }?.second ?: return@mapNotNull null
                        if (!settings.filterFollowedUserContent && content.isFollowing) return@mapNotNull null
                        item.takeIf { getFeedAdBlockReason(content, FeedAdBlockSettings()) != null }
                    }
                }
            }
        }

        val adBlockedContents = mutableListOf<Pair<FilterableContent, String>>()
        val nonAdContents = filterableContents.filter { content ->
            val blockReason = getFeedAdBlockReason(content, settings.adBlockSettings)
            if (blockReason != null) adBlockedContents.add(content to blockReason)
            blockReason == null
        }

        val contentFilterResult = contentFilterPipeline.filter(nonAdContents)
        val allBlocked = adBlockedContents + contentFilterResult.blocked
        if (allBlocked.isNotEmpty()) {
            saveBlockedFeedRecords(blockedFeedRecordDao, allBlocked)
        }

        return itemContentPairs
            .mapNotNull { (item, content) ->
                item.takeIf { (!settings.filterFollowedUserContent && content.isFollowing) || contentFilterResult.kept.any { it === content } }
            }.filterDetailsKeywords()
    }

    private suspend fun resolveRawContent(item: FeedDisplayItem): DataHolder.Content =
        item.raw?.takeUnless { it is DataHolder.DummyContent } ?: when (val dest = item.navDestination) {
            is Article -> contentDetailProvider.get(dest) ?: DataHolder.DummyContent
            is Pin -> contentDetailProvider.get(dest) ?: DataHolder.DummyContent
            else -> DataHolder.DummyContent
        }

    private fun List<FeedDisplayItem>.filterDetailsKeywords(): List<FeedDisplayItem> = filter { item ->
        detailsPostFilterKeywords.none { keyword -> item.details.contains(keyword) }
    }
}

private val detailsPostFilterKeywords = listOf("感兴趣", "购买")
