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

package com.github.zly2006.zhihu.viewmodel.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.HistoryType
import com.github.zly2006.zhihu.data.LocalHistoryStorage
import com.github.zly2006.zhihu.data.OnlineHistoryDeletePair
import com.github.zly2006.zhihu.data.OnlineHistoryItem
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import io.ktor.client.HttpClient
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class OnlineHistoryViewModel(
    private val historyStorage: () -> LocalHistoryStorage,
) : BaseFeedViewModel() {
    @Serializable
    private data class HistoryTotal(
        val disabled: Boolean? = null,
    )

    private val initialUrl = "https://api.zhihu.com/unify-consumption/read_history?offset=0&limit=10"
    private val deletionPairs = mutableMapOf<String, OnlineHistoryDeletePair>()
    private val localHistory get() = historyStorage()
    private var loaded = false
    private var accountClient: HttpClient? = null
    private var accountGeneration = 0
    private var recordingGeneration = 0

    /** 分页和删除串行，已返回的删除不能被在途旧页面重新插入。 */
    private var historyRequests = Mutex()

    var accountId: String? = null
        private set
    var recordingEnabled by mutableStateOf(true)
        private set
    var isChangingRecording by mutableStateOf(false)
        private set

    fun loadFor(environment: PaginationEnvironment, accountId: String) {
        val client = environment.httpClient()
        val changedAccount = this.accountId != accountId || accountClient !== client
        if (changedAccount) {
            this.accountId = accountId
            accountClient = client
            accountGeneration++
            historyRequests = Mutex()
            recordingEnabled = true
            isChangingRecording = false
            clearLoadedItems()
            loaded = false
        }
        if (changedAccount || (!loaded && displayItems.isEmpty() && !isLoading)) refresh(environment)
    }

    fun clearForGuest() {
        accountId = null
        accountClient = null
        accountGeneration++
        historyRequests = Mutex()
        loaded = false
        recordingEnabled = true
        isChangingRecording = false
        resetForRefresh()
        clearLoadedItems()
    }

    private fun markCleared() {
        resetForRefresh()
        clearLoadedItems()
        isRefreshPending = false
        loaded = true
        lastPaging = ZhihuPaging(isEnd = true, next = "")
    }

    private fun clearLoadedItems() {
        replaceDisplayItems(emptyList())
        deletionPairs.clear()
    }

    override suspend fun fetchFeeds(environment: PaginationEnvironment) {
        val client = accountClient ?: return
        val generation = accountGeneration
        val pageGeneration = pagingGeneration
        historyRequests.withLock {
            if (isCurrentAccount(environment, generation, client) && pageGeneration == pagingGeneration && recordingEnabled) {
                // 历史卡片不是 Feed；prepareResponse 一起投影原始条目、删除键和本地历史。
                loadJsonPage(
                    environment,
                    fetch = {
                        val nextUrl = lastPaging?.next
                        val url = (nextUrl ?: initialUrl).replace("http://", "https://")
                        environment.fetchJson(url, if (nextUrl != null) "" else "data[*].content,excerpt,headline,target.author.badge_v2")
                    },
                    decode = { emptyList() },
                )
            }
        }
    }

    /** HTTP 成功不代表业务成功；不猜测逐条结果，明确 error 时保留整批选择。 */
    private suspend fun HttpResponse.checkHistorySuccess() {
        raiseForStatus()
        check(status.isSuccess()) { DomainStrings.historyRequestFailed(status) }
        val text = bodyAsText()
        if (text.isBlank()) return
        val json = ZhihuJson.json.parseToJsonElement(text) as? JsonObject
            ?: error(DomainStrings.historyBadResponse)
        check(json["error"] == null || json["error"] == JsonNull) { DomainStrings.historyUpdateFailed }
    }

    /** 同一账号重登录会替换 client；A→B→A 的迟到响应不能仅凭账号字符串识别。 */
    private fun isCurrentAccount(environment: PaginationEnvironment, generation: Int, client: HttpClient): Boolean =
        generation == accountGeneration && accountId != null && accountClient === client && environment.accountClient.isCurrent && environment.httpClient() === client

    suspend fun loadRecordingSetting(environment: PaginationEnvironment, accountId: String) {
        val client = accountClient ?: return
        val generation = accountGeneration
        if (this.accountId != accountId || !isCurrentAccount(environment, generation, client) || isChangingRecording) return
        val settingGeneration = ++recordingGeneration
        try {
            val response = environment
                .get("https://api.zhihu.com/read_history/total") {
                    if (!isCurrentAccount(environment, generation, client)) throw CancellationException("加载期间账户已切换")
                }.raiseForStatus()
            val json = ZhihuJson.json.parseToJsonElement(response.bodyAsText()).jsonObject
            currentCoroutineContext().ensureActive()
            if (!isCurrentAccount(environment, generation, client) || settingGeneration != recordingGeneration) return
            val disabled = ZhihuJson.decodeJson<HistoryTotal>(json).disabled ?: return
            val wasEnabled = recordingEnabled
            if (disabled) localHistory.setRecordingEnabled(false)
            recordingEnabled = !disabled
            if (disabled) {
                markCleared()
            } else if (!wasEnabled) {
                refresh(environment)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isCurrentAccount(environment, generation, client) && settingGeneration == recordingGeneration) throw e
        }
    }

    suspend fun setRecordingEnabled(environment: PaginationEnvironment, enabled: Boolean): Boolean {
        val client = accountClient ?: return false
        val generation = accountGeneration
        if (!isCurrentAccount(environment, generation, client) || isChangingRecording || recordingEnabled == enabled) return false
        isChangingRecording = true
        val settingGeneration = ++recordingGeneration
        try {
            return historyRequests.withLock {
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                val response = environment.post("https://api.zhihu.com/read_history/set_switch") {
                    if (!isCurrentAccount(environment, generation, client)) throw CancellationException("操作期间账户已切换")
                    contentType(ContentType.Application.Json)
                    setBody(buildJsonObject { put("enabled", enabled) }.toString())
                }
                response.checkHistorySuccess()
                currentCoroutineContext().ensureActive()
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                if (!enabled) localHistory.clearAndSave()
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                localHistory.setRecordingEnabled(enabled)
                recordingEnabled = enabled
                if (enabled) refresh(environment) else markCleared()
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isCurrentAccount(environment, generation, client)) return false
            throw e
        } finally {
            if (generation == accountGeneration && settingGeneration == recordingGeneration) isChangingRecording = false
        }
    }

    override suspend fun prepareResponse(environment: PaginationEnvironment, data: List<Feed>, rawData: JsonArray): () -> Unit {
        if (!recordingEnabled) return {}
        val localArticles = buildMap {
            for (entry in localHistory.read()) if (entry is Article && entry !in this) put(entry, entry)
        }
        val items = mutableListOf<FeedDisplayItem>()
        val pairs = mutableMapOf<String, OnlineHistoryDeletePair>()
        for (element in rawData) {
            val item = runCatching { ZhihuJson.decodeJson<OnlineHistoryItem>(element) }.getOrNull() ?: continue
            val entry = item.data
            val summary = entry.content?.summary
            val authorName = entry.content?.authorName
            val nav = resolveContent(entry.action.url)
            val type = nav?.let(HistoryType::from)?.takeUnless { it == HistoryType.OTHER }
                ?: HistoryType.fromContentType(entry.extra.contentType)
            val pair = OnlineHistoryDeletePair(entry.extra.contentToken, entry.extra.contentType)
            val destination = if (nav is Article) {
                val known = localArticles[nav] ?: nav
                known.copy(
                    title = entry.header.title.ifBlank { known.title },
                    authorName = authorName?.takeIf(String::isNotBlank) ?: known.authorName,
                    excerpt = summary?.takeIf(String::isNotBlank) ?: known.excerpt,
                    questionId = if (nav.type == ArticleType.Answer) {
                        entry.extra.questionToken
                            .toLongOrNull()
                            ?.takeIf { it > 0 } ?: known.questionId
                    } else {
                        known.questionId
                    },
                )
            } else {
                nav
            }
            val key = "online:${pair.contentType}:${pair.contentToken}"
            pairs[key] = pair
            items += FeedDisplayItem(
                title = entry.header.title,
                summary = summary.orEmpty(),
                details = entry.matrix
                    ?.firstOrNull()
                    ?.data
                    ?.text
                    ?.takeIf(String::isNotBlank) ?: HistoryType.displayName(type),
                feed = null,
                destination = destination,
                avatarSrc = (destination as? Article)?.avatarSrc,
                authorName = authorName,
                historyType = type,
                titleBadges = entry.header.badges,
                historyKey = key,
            )
        }
        return {
            if (isRefreshPending) clearLoadedItems()
            commitDisplayPage(items, data, rawData)
            deletionPairs.putAll(pairs)
            loaded = true
        }
    }

    suspend fun deleteItems(environment: PaginationEnvironment, keys: Set<String>): Boolean {
        val client = accountClient ?: return false
        val generation = accountGeneration
        if (keys.isEmpty() || !isCurrentAccount(environment, generation, client)) return false
        try {
            return historyRequests.withLock {
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                val pairs = keys.mapTo(linkedSetOf()) { key -> checkNotNull(deletionPairs[key]) { DomainStrings.historySelectionChanged } }
                val response = environment.post("https://api.zhihu.com/read_history/batch_del") {
                    if (!isCurrentAccount(environment, generation, client)) throw CancellationException("操作期间账户已切换")
                    contentType(ContentType.Application.Json)
                    setBody(
                        buildJsonObject {
                            put(
                                "pairs",
                                buildJsonArray {
                                    for (pair in pairs) {
                                        add(
                                            buildJsonObject {
                                                put("content_token", pair.contentToken)
                                                put("content_type", pair.contentType)
                                            },
                                        )
                                    }
                                },
                            )
                            put("clear", false)
                        }.toString(),
                    )
                }
                response.checkHistorySuccess()
                currentCoroutineContext().ensureActive()
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                removeDisplayItems { it.stableKey in keys }
                for (key in keys) deletionPairs.remove(key)
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isCurrentAccount(environment, generation, client)) return false
            throw e
        }
    }

    suspend fun clearAllHistory(environment: PaginationEnvironment): Boolean {
        val client = accountClient ?: return false
        val generation = accountGeneration
        if (!isCurrentAccount(environment, generation, client)) return false
        try {
            return historyRequests.withLock {
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                val response = environment.post("https://api.zhihu.com/read_history/batch_del") {
                    if (!isCurrentAccount(environment, generation, client)) throw CancellationException("操作期间账户已切换")
                    contentType(ContentType.Application.Json)
                    setBody(
                        buildJsonObject {
                            put("pairs", buildJsonArray {})
                            put("clear", true)
                        }.toString(),
                    )
                }
                response.checkHistorySuccess()
                currentCoroutineContext().ensureActive()
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                localHistory.clearAndSave()
                if (!isCurrentAccount(environment, generation, client)) return@withLock false
                markCleared()
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isCurrentAccount(environment, generation, client)) return false
            throw e
        }
    }
}
