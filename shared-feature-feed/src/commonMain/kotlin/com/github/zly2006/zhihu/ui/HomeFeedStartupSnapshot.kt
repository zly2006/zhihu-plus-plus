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

package com.github.zly2006.zhihu.ui

import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.RecommendationMode
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.platform.AppTextFile
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import com.github.zly2006.zhihu.viewmodel.feed.HomeFeedStateViewModel
import com.github.zly2006.zhihu.viewmodel.filter.ContentFilterDatabase
import com.github.zly2006.zhihu.viewmodel.filter.readHomeFeedFilterPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

private const val HOME_FEED_STARTUP_CACHE_FILE_PREFIX = "home_feed_startup_cache_"
private const val HOME_FEED_STARTUP_CACHE_FILE_SUFFIX = ".json"
private const val HOME_FEED_STARTUP_SNAPSHOT_MAX_ITEMS = 10
private const val HOME_FEED_STARTUP_SNAPSHOT_VERSION = 2

internal val HOME_FEED_FILTER_SETTING_KEYS = setOf(
    "qualityFilterMode",
    "answerVoteupThreshold",
    "articleVoteupThreshold",
    "articleFollowersThreshold",
    "videoVoteThreshold",
    "videoFollowersThreshold",
    "questionAnswerThreshold",
    "questionFollowersThreshold",
    "enableContentFilter",
    "reverseBlock",
    "filterFollowedUserContent",
    "enableKeywordBlocking",
    "enableNLPBlocking",
    "nlpSimilarityThreshold",
    "enableUserBlocking",
    "enableTopicBlocking",
    "topicBlockingThreshold",
    "blockZhihuAdPlatform",
    "blockZhihuSchool",
    "blockWeChatOfficialAccount",
    "blockPaidContent",
)

internal fun shouldContinueEmptyHomeFeed(
    mode: RecommendationMode,
    completedPageCount: Int,
    isEmpty: Boolean,
    hasNextPage: Boolean,
    isLoading: Boolean,
    hasError: Boolean,
): Boolean = mode != RecommendationMode.LOCAL && completedPageCount > 0 && isEmpty && hasNextPage && !isLoading && !hasError

@Serializable
private data class HomeFeedStartupSnapshot(
    val version: Int,
    val filterFingerprint: String,
    val items: List<FeedDisplayItem>,
)

fun homeFeedStartupCacheFileName(recommendationMode: RecommendationMode, owner: String? = null): String =
    HOME_FEED_STARTUP_CACHE_FILE_PREFIX + recommendationMode.key + owner?.let { "_$it" }.orEmpty() + HOME_FEED_STARTUP_CACHE_FILE_SUFFIX

fun encodeHomeFeedStartupSnapshot(items: List<FeedDisplayItem>, filterFingerprint: String): String? {
    // raw 的多态内容自带 type 字段，会与 kotlinx.serialization 的默认类型判别字段冲突；启动恢复也不需要这份可重新获取的详情缓存。
    val snapshotItems = items.take(HOME_FEED_STARTUP_SNAPSHOT_MAX_ITEMS).map { it.copy(raw = null) }

    return try {
        ZhihuJson.json.encodeToString(
            HomeFeedStartupSnapshot(HOME_FEED_STARTUP_SNAPSHOT_VERSION, filterFingerprint, snapshotItems),
        )
    } catch (error: Exception) {
        AppLog.e("HomeFeedStartupSnapshot", "Failed to encode home feed startup snapshot", error)
        null
    }
}

fun decodeHomeFeedStartupSnapshot(serialized: String?, filterFingerprint: String): List<FeedDisplayItem> {
    if (serialized.isNullOrBlank()) return emptyList()

    return runCatching {
        val snapshot = ZhihuJson.json.decodeFromString<HomeFeedStartupSnapshot>(serialized)
        if (snapshot.version != HOME_FEED_STARTUP_SNAPSHOT_VERSION || snapshot.filterFingerprint != filterFingerprint) {
            return@runCatching emptyList()
        }
        /** 旧 RULES 卡片把过滤说明写进正文，不能把这份有损结果当成可复检内容。 */
        if (snapshot.items.any { it.isQualityFiltered && it.qualityFilterReason == null }) return@runCatching emptyList()
        snapshot.items
    }.getOrDefault(emptyList())
}

/** 账号、手动刷新或规则发生变化时，不能再提交旧快照。 */
internal suspend fun restoreHomeFeed(
    viewModel: HomeFeedStateViewModel,
    paginationEnvironment: PageEnvironment,
    settings: SettingsStore,
    filterDatabase: ContentFilterDatabase,
    startupCacheFile: AppTextFile,
    autoRefreshOnStartup: Boolean,
    isBrowserPlatform: Boolean,
    userMessages: UserMessageSink,
) {
    viewModel.startupAttempted = true
    try {
        if (autoRefreshOnStartup) {
            viewModel.refresh(paginationEnvironment)
            return
        }
        val generation = viewModel.pageGeneration
        val client = paginationEnvironment.httpClient()

        fun superseded() = generation != viewModel.pageGeneration || paginationEnvironment.httpClient() !== client || viewModel.isLoading

        val serialized = withContext(Dispatchers.Default) {
            runCatching { startupCacheFile.read() }
        }.getOrElse {
            if (isBrowserPlatform) userMessages.showShortMessage(FeedStrings.cacheReadFailed)
            null
        }
        if (superseded()) return
        if (serialized.isNullOrBlank()) {
            viewModel.refresh(paginationEnvironment)
            return
        }
        val policy = readHomeFeedFilterPolicy(settings, filterDatabase)
        val cachedItems = withContext(Dispatchers.Default) { decodeHomeFeedStartupSnapshot(serialized, policy.fingerprint) }
        if (superseded()) return
        if (cachedItems.isEmpty()) {
            viewModel.refresh(paginationEnvironment)
            return
        }
        viewModel.remoteHistory.awaitRecentPage()
        val unreadCachedItems = viewModel.remoteHistory.filterRemoteReads(cachedItems)
        val currentPolicy = readHomeFeedFilterPolicy(settings, filterDatabase)
        if (superseded()) return
        if (unreadCachedItems.isEmpty() || currentPolicy.fingerprint != policy.fingerprint) {
            viewModel.refresh(paginationEnvironment)
        } else {
            viewModel.restoreStartupItems(unreadCachedItems, policy.fingerprint)
        }
    } catch (e: CancellationException) {
        viewModel.startupAttempted = false
        throw e
    } catch (e: Exception) {
        AppLog.e("HomeScreen", "Failed to validate home feed snapshot", e)
        if (!viewModel.isLoading && viewModel.displayItems.isEmpty()) viewModel.refresh(paginationEnvironment)
    }
}
