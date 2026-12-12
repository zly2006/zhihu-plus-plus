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
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.navDestination
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.platform.SettingsReader
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.platformSemanticRuntimeGeneration
import com.github.zly2006.zhihu.util.ZhihuFetchSignature
import com.github.zly2006.zhihu.viewmodel.FeedDisplaySettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

data class FeedAdBlockSettings(
    val blockZhihuAdPlatform: Boolean = true,
    val blockZhihuSchool: Boolean = true,
    val blockWeChatOfficialAccount: Boolean = true,
    val blockPaidContent: Boolean = true,
)

fun getFeedAdBlockReason(
    content: FilterableContent,
    settings: FeedAdBlockSettings,
): String? = when (val raw = content.raw) {
    is DataHolder.Answer if settings.blockPaidContent && raw.paidInfo != null -> "知乎盐选付费内容"
    is DataHolder.Answer -> getLinkBasedAdReason(raw.content, settings)
    is DataHolder.Article if settings.blockPaidContent && raw.paidInfo != null -> "知乎盐选付费内容"
    is DataHolder.Article -> getLinkBasedAdReason(raw.content, settings)
    is DataHolder.Pin -> getLinkBasedAdReason(raw.contentHtml, settings)
    else -> null
}

private fun getLinkBasedAdReason(
    content: String,
    settings: FeedAdBlockSettings,
): String? {
    if (settings.blockZhihuAdPlatform && "xg.zhihu.com" in content) return "知乎广告平台内容"
    if (settings.blockZhihuSchool && ("d.zhihu.com" in content || "data-edu-card-id" in content)) return "知乎学堂内容"
    if (settings.blockWeChatOfficialAccount && "mp.weixin.qq.com" in content) return "微信公众号文章"
    return null
}

/** 一轮过滤只读取一次规则；指纹与实际执行使用同一份内容。 */
data class FeedFilterRules(
    val keywords: List<BlockedKeyword>,
    val blockedUsers: Set<String>,
    val blockedQuestionAuthors: Set<String>,
    val blockedTopics: Map<String, String>,
)

suspend fun readFeedFilterRules(database: ContentFilterDatabase): FeedFilterRules = FeedFilterRules(
    database.blockedKeywordDao().getAllKeywords(),
    database.blockedUserDao().getAllUsers().mapTo(hashSetOf()) { it.userId },
    database.blockedQuestionAuthorDao().getAllUsers().mapTo(hashSetOf()) { it.userId },
    database.blockedTopicDao().getAllTopics().associate { it.topicId to it.topicName },
)

/** 与规则读取共用表边界，保留每次订阅的初始通知；曝光和屏蔽日志不使规则失效。 */
fun observeFeedFilterRuleChanges(database: ContentFilterDatabase): Flow<Unit> = (
    KeywordType.entries.flatMap { type ->
        KeywordScope.entries.map { scope ->
            database.blockedKeywordDao().observeKeywordsByType(type.name, scope.name).map { Unit }
        }
    } + listOf(
        database.blockedUserDao().observeAllUsers().map { Unit },
        database.blockedQuestionAuthorDao().observeAllUsers().map { Unit },
        database.blockedTopicDao().observeAllTopics().map { Unit },
    )
).merge()

data class HomeFeedFilterPolicy(
    val displaySettings: FeedDisplaySettings,
    val filterSettings: FeedFilterSettings,
    val rules: FeedFilterRules,
    /** 0 保留原指纹，Android 不因非 Android 模型接线失效既有快照。 */
    val semanticRuntimeGeneration: Long = 0,
) {
    val fingerprint: String = ZhihuFetchSignature.md5Hex(
        ZhihuJson.json
            .encodeToString(
                listOf(
                    displaySettings.toString(),
                    filterSettings.toString(),
                    ZhihuJson.json.encodeToString(rules.keywords.map { ZhihuJson.json.encodeToString(it.copy(id = 0, createdTime = 0)) }.sorted()),
                    ZhihuJson.json.encodeToString(rules.blockedUsers.sorted()),
                    ZhihuJson.json.encodeToString(rules.blockedQuestionAuthors.sorted()),
                    ZhihuJson.json.encodeToString(rules.blockedTopics.keys.sorted()),
                ) + if (semanticRuntimeGeneration == 0L) emptyList() else listOf("semanticRuntime:$semanticRuntimeGeneration"),
            ).encodeToByteArray(),
    )
}

suspend fun readHomeFeedFilterPolicy(settings: SettingsStore, database: ContentFilterDatabase): HomeFeedFilterPolicy {
    val (display, filter) = settings.readBatch { FeedDisplaySettings(this) to toFeedFilterSettings() }
    return HomeFeedFilterPolicy(display, filter, readFeedFilterRules(database), platformSemanticRuntimeGeneration.value)
}

/** 复检只使用现有内容，不请求详情或重新登记曝光。 */
suspend fun recheckHomeFeedItems(
    items: List<FeedDisplayItem>,
    policy: HomeFeedFilterPolicy,
    database: ContentFilterDatabase,
    onNlpBlocked: ((Collection<FilterableContent>) -> Unit)? = null,
): List<FeedDisplayItem> {
    val contentItems = items.filter { it.feed != null || it.navDestination != null || it.filterFacts != null }
    val filtered = FeedDisplayFilterPipeline(
        settings = policy.filterSettings,
        contentDetailProvider = ContentDetailProvider { null },
        database = database,
        displaySettings = policy.displaySettings,
        rules = policy.rules,
        onNlpBlocked = onNlpBlocked,
    ).filter(contentItems).associateBy { it.stableKey }
    val contentKeys = contentItems.mapTo(hashSetOf()) { it.stableKey }
    return items.mapNotNull { if (it.stableKey in contentKeys) filtered[it.stableKey] else it }
}

data class FeedFilterSettings(
    val enableContentFilter: Boolean = true,
    val reverseBlock: Boolean = false,
    val filterFollowedUserContent: Boolean = false,
    val enableKeywordBlocking: Boolean = true,
    val enableNlpBlocking: Boolean = true,
    val nlpSimilarityThreshold: Double = 0.8,
    val enableUserBlocking: Boolean = true,
    val enableTopicBlocking: Boolean = true,
    val topicBlockingThreshold: Int = 1,
    val adBlockSettings: FeedAdBlockSettings = FeedAdBlockSettings(),
)

fun SettingsReader.toFeedFilterSettings(): FeedFilterSettings = FeedFilterSettings(
    enableContentFilter = getBoolean("enableContentFilter", true),
    reverseBlock = getBoolean("reverseBlock", false),
    filterFollowedUserContent = getBoolean("filterFollowedUserContent", false),
    enableKeywordBlocking = getBoolean("enableKeywordBlocking", true),
    enableNlpBlocking = getBoolean("enableNLPBlocking", true),
    nlpSimilarityThreshold = getFloat("nlpSimilarityThreshold", 0.8f).toDouble(),
    enableUserBlocking = getBoolean("enableUserBlocking", true),
    enableTopicBlocking = getBoolean("enableTopicBlocking", true),
    topicBlockingThreshold = getInt("topicBlockingThreshold", 1),
    adBlockSettings = FeedAdBlockSettings(
        blockZhihuAdPlatform = getBoolean("blockZhihuAdPlatform", true),
        blockZhihuSchool = getBoolean("blockZhihuSchool", true),
        blockWeChatOfficialAccount = getBoolean("blockWeChatOfficialAccount", true),
        blockPaidContent = getBoolean("blockPaidContent", true),
    ),
)
