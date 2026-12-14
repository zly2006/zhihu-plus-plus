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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.data.Feed
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.flattenFeeds
import com.github.zly2006.zhihu.data.pinSummaryText
import com.github.zly2006.zhihu.data.toDisplayItem
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Topic
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.viewmodel.ContentLoadEnvironment
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import io.ktor.http.Url
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class TopicDetail(
    val id: String,
    val name: String = "",
    val excerpt: String = "",
    val avatarUrl: String? = null,
    val followersCount: Int = 0,
    val questionsCount: Int = 0,
    val isFollowing: Boolean = false,
    val topicId: Long? = null,
    val totalPv: String = "",
    val discussCount: String = "",
)

enum class TopicFeedTab(
    private val titleText: () -> String,
) {
    Discussion({ ContentStrings.discussion }),
    Ideas({ ContentStrings.posts }),
    Unanswered({ ContentStrings.unanswered }),
    ;

    val title: String get() = titleText()
}

enum class TopicDiscussionSort(
    private val titleText: () -> String,
) {
    Essence({ ContentStrings.essence }),
    Hot({ ContentStrings.hottest }),
    Timeline({ ContentStrings.latest }),
    ;

    val title: String get() = titleText()
}

enum class TopicIdeasSort(
    private val titleText: () -> String,
    val endpoint: String,
) {
    Hot({ ContentStrings.hottest }, "pin-hot"),
    Latest({ ContentStrings.latest }, "pin-new"),
    ;

    val title: String get() = titleText()
}

@Serializable
data class TopicPinFeed(
    val type: String,
    val target: TopicPinTarget,
)

@Serializable
data class TopicPinTarget(
    val id: JsonPrimitive,
    val type: String,
    val url: String = "",
    val author: TopicPinAuthor,
    val title: String = "",
    val excerpt: String = "",
    val content: String = "",
    val plainContent: String = "",
    val counter: TopicPinCounter = TopicPinCounter(),
)

@Serializable
data class TopicPinAuthor(
    val avatarUrl: String = "",
    val name: String = "",
)

@Serializable
data class TopicPinCounter(
    val applaud: Int = 0,
    val comment: Int = 0,
    val favorite: Int = 0,
    val forward: Int = 0,
    val pv: Int = 0,
)

@Serializable
private data class TopicPaging(
    val isEnd: Boolean = true,
    val next: String? = null,
)

private enum class TopicPageRequest { Append, Refresh }

class TopicViewModel(
    private val topicId: String,
    initialDetail: TopicDetail? = null,
) : ViewModel() {
    var detail by mutableStateOf(initialDetail)
        private set
    val items = mutableStateListOf<FeedDisplayItem>()
    private val pinTargets = mutableMapOf<String, TopicPinTarget>()

    fun localizedItem(item: FeedDisplayItem): FeedDisplayItem {
        val target = pinTargets[item.stableKey] ?: return item
        return item.copy(
            title = target.title.ifBlank { ContentStrings.pin },
            details = ContentStrings.pinDetails(target.counter.applaud, target.counter.comment),
        )
    }

    var selectedTab by mutableStateOf(TopicFeedTab.Discussion)
        private set
    var discussionSort by mutableStateOf(TopicDiscussionSort.Hot)
        private set
    var ideasSort by mutableStateOf(TopicIdeasSort.Hot)
        private set
    private var pageRequest by mutableStateOf<TopicPageRequest?>(null)
    private var failedRefresh = false
    val isLoading: Boolean get() = pageRequest != null
    val isRefreshing: Boolean get() = pageRequest == TopicPageRequest.Refresh
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var detailErrorMessage by mutableStateOf<String?>(null)
        private set
    var isDetailLoading by mutableStateOf(false)
        private set
    private var nextUrl: String? = null
    private val fetchedPageUrls = mutableSetOf<String>()
    var completedPageCount by mutableIntStateOf(0)
        private set
    var isEnd by mutableStateOf(false)
        private set
    private var requestGeneration = 0L
    private var loadJob: Job? = null
    var isFollowingChanging by mutableStateOf(false)
        private set

    private var detailLoadJob: Job? = null
    private var detailLoadGeneration = 0
    private var section = ""
    private var visitRecorded = false

    override fun onCleared() {
        detailLoadGeneration++
        detailLoadJob?.cancel()
        super.onCleared()
    }

    suspend fun loadDetail(environment: ContentLoadEnvironment) {
        if (isDetailLoading || isFollowingChanging) return
        val generation = ++detailLoadGeneration
        val client = environment.httpClient()
        detailLoadJob = currentCoroutineContext()[Job]
        isDetailLoading = true
        detailErrorMessage = null
        try {
            val json = environment.fetchJson(
                "https://www.zhihu.com/api/v5.1/topics/$topicId",
                "name,excerpt,avatar_url,followers_count,questions_count,is_following,topic_id,total_pv,discuss_count",
            ) ?: error(ContentStrings.topicDetailEmptyResponse)
            val loadedDetail = ZhihuJson.decodeJson(TopicDetail.serializer(), json)
            currentCoroutineContext().ensureActive()
            if (generation != detailLoadGeneration || environment.httpClient() !== client) {
                throw CancellationException("加载已失效")
            }
            detail = loadedDetail
            // 下拉刷新和关注操作也会更新详情，只在首次成功显示时记一次访问。
            if (!visitRecorded) {
                visitRecorded = true
                environment.recordHistoryVisit(Topic(id = topicId, name = loadedDetail.name, section = section))
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (generation == detailLoadGeneration && environment.httpClient() === client) {
                detailErrorMessage = error.message?.takeIf(String::isNotBlank) ?: ContentStrings.topicLoadFailed
            }
        } finally {
            if (generation == detailLoadGeneration) {
                isDetailLoading = false
                detailLoadJob = null
            }
        }
    }

    fun selectTab(environment: PaginationEnvironment, tab: TopicFeedTab) {
        if (selectedTab == tab) return
        loadJob?.cancel()
        loadJob = null
        pageRequest = null
        selectedTab = tab
        items.clear()
        pinTargets.clear()
        fetchedPageUrls.clear()
        errorMessage = null
        nextUrl = null
        isEnd = false
        requestGeneration++
        loadMore(environment)
    }

    fun selectDiscussionSort(environment: PaginationEnvironment, sort: TopicDiscussionSort) {
        if (discussionSort == sort) return
        loadJob?.cancel()
        loadJob = null
        pageRequest = null
        discussionSort = sort
        items.clear()
        pinTargets.clear()
        fetchedPageUrls.clear()
        errorMessage = null
        nextUrl = null
        isEnd = false
        requestGeneration++
        loadMore(environment)
    }

    fun selectIdeasSort(environment: PaginationEnvironment, sort: TopicIdeasSort) {
        if (ideasSort == sort) return
        loadJob?.cancel()
        loadJob = null
        pageRequest = null
        ideasSort = sort
        items.clear()
        pinTargets.clear()
        fetchedPageUrls.clear()
        errorMessage = null
        nextUrl = null
        isEnd = false
        requestGeneration++
        loadMore(environment)
    }

    private suspend fun loadPage(environment: PaginationEnvironment, replace: Boolean) {
        val generation = requestGeneration
        val client = environment.httpClient()
        try {
            val url = (if (replace) null else nextUrl) ?: topicFeedUrl(topicId, selectedTab, discussionSort, ideasSort)
            val json = environment.fetchJson(url, "data[*].content,excerpt,target.author.badge_v2")
                ?: error(ContentStrings.topicContentEmptyResponse)
            currentCoroutineContext().ensureActive()
            if (generation != requestGeneration || !environment.accountClient.isCurrent || environment.httpClient() !== client) return
            val responseItems = json["data"] as? JsonArray ?: error(ContentStrings.topicContentEmptyResponse)
            val pins = mutableMapOf<String, TopicPinTarget>()
            val decodedItems = if (selectedTab == TopicFeedTab.Ideas) {
                decodeTopicPinFeeds(json) { item, target -> pins[item.stableKey] = target }
            } else {
                responseItems
                    .mapNotNull { element ->
                        runCatching { ZhihuJson.decodeJson<Feed>(element) }.getOrNull()
                    }.flattenFeeds()
                    .map { it.toDisplayItem(enableQualityFilter = false) }
            }
            if (responseItems.isNotEmpty() && decodedItems.isEmpty()) error(ContentStrings.topicContentDecodeError(responseItems.size))
            val loadedItems = if (selectedTab == TopicFeedTab.Discussion) {
                val settings = environment.feedDisplaySettings()
                decodedItems.mapNotNull(settings::applyQualityFilter)
            } else {
                decodedItems
            }
            val paging = json["paging"]?.let { ZhihuJson.decodeJson<TopicPaging>(it) }
            val rawNext = paging?.next?.takeIf(String::isNotBlank)
            val next = rawNext?.let(::normalizeTopicPagingUrl)
            if (replace && rawNext != null && next == null) error(ContentStrings.untrustedPagingUrl)

            // 首刷失败时旧列表、想法元数据及追加游标必须仍属同一页。
            if (replace) {
                items.clear()
                pinTargets.clear()
                fetchedPageUrls.clear()
            }
            pinTargets.putAll(pins)
            val seen = items.mapTo(mutableSetOf(), FeedDisplayItem::stableKey)
            items.addAll(loadedItems.filter { seen.add(it.stableKey) })
            nextUrl = next
            fetchedPageUrls += url
            isEnd = if (rawNext != null && next == null) {
                errorMessage = ContentStrings.untrustedPagingUrl
                true
            } else {
                paging?.isEnd != false || next == null || next in fetchedPageUrls
            }
            completedPageCount++
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            if (generation == requestGeneration && environment.accountClient.isCurrent && environment.httpClient() === client) {
                failedRefresh = replace
                errorMessage = error.message ?: error::class.simpleName ?: ContentStrings.unknownError
            }
        } finally {
            if (generation == requestGeneration) pageRequest = null
        }
    }

    fun refresh(environment: PaginationEnvironment) = requestPage(environment, replace = true)

    fun loadMore(environment: PaginationEnvironment) {
        if (!isEnd && (errorMessage == null || failedRefresh)) requestPage(environment, replace = false)
    }

    private fun requestPage(environment: PaginationEnvironment, replace: Boolean) {
        if (isLoading || loadJob?.isActive == true) return
        failedRefresh = false
        errorMessage = null
        pageRequest = if (replace) TopicPageRequest.Refresh else TopicPageRequest.Append
        loadJob = viewModelScope.launch { loadPage(environment, replace) }
    }

    fun retry(environment: PaginationEnvironment) {
        if (failedRefresh || isEnd) {
            refresh(environment)
        } else {
            errorMessage = null
            loadMore(environment)
        }
    }

    fun initializeSection(
        section: String,
        tab: TopicFeedTab = if (section == "unanswered") TopicFeedTab.Unanswered else TopicFeedTab.Discussion,
        discussion: TopicDiscussionSort = when (section) {
            "top-answers" -> TopicDiscussionSort.Essence
            "newest" -> TopicDiscussionSort.Timeline
            else -> TopicDiscussionSort.Hot
        },
        ideas: TopicIdeasSort = TopicIdeasSort.Hot,
    ) {
        this.section = section
        selectedTab = tab
        discussionSort = discussion
        ideasSort = ideas
    }

    suspend fun setFollowing(environment: ZhihuApiEnvironment, following: Boolean): Result<Unit> {
        val current = detail ?: return Result.failure(IllegalStateException(ContentStrings.topicDetailsNotLoaded))
        if (isFollowingChanging || current.isFollowing == following) return Result.success(Unit)
        isFollowingChanging = true
        detail = current.copy(
            isFollowing = following,
            followersCount = (current.followersCount + if (following) 1 else -1).coerceAtLeast(0),
        )
        return runCatching {
            val endpoint = "https://www.zhihu.com/api/v4/topics/$topicId/followers"
            if (following) environment.post(endpoint) else environment.delete(endpoint)
        }.mapCatching { response ->
            response.raiseForStatus()
            Unit
        }.onFailure {
            detail = current
        }.also {
            isFollowingChanging = false
        }
    }
}

fun topicFeedUrl(
    topicId: String,
    tab: TopicFeedTab,
    discussionSort: TopicDiscussionSort = TopicDiscussionSort.Hot,
    ideasSort: TopicIdeasSort = TopicIdeasSort.Hot,
): String = when (tab) {
    TopicFeedTab.Discussion -> {
        when (discussionSort) {
            TopicDiscussionSort.Essence -> "https://www.zhihu.com/api/v5.1/topics/$topicId/feeds/top_activity/v2?limit=20&offset=0"
            TopicDiscussionSort.Hot -> "https://www.zhihu.com/api/v5.1/topics/$topicId/feeds/essence/v2?limit=20&offset=0"
            TopicDiscussionSort.Timeline -> "https://www.zhihu.com/api/v5.1/topics/$topicId/feeds/timeline_activity/v2?limit=20&offset=0"
        }
    }

    TopicFeedTab.Ideas -> {
        "https://www.zhihu.com/api/v5.1/topics/$topicId/feeds/${ideasSort.endpoint}?offset=0&limit=10"
    }

    TopicFeedTab.Unanswered -> {
        "https://www.zhihu.com/api/v5.1/topics/$topicId/feeds/top_question/v2?limit=20&offset=0"
    }
}

fun decodeTopicPinFeeds(
    json: kotlinx.serialization.json.JsonObject,
    onDecoded: (FeedDisplayItem, TopicPinTarget) -> Unit = { _, _ -> },
): List<FeedDisplayItem> =
    (json["data"] as? JsonArray).orEmpty().mapNotNull { element ->
        runCatching { ZhihuJson.decodeJson<TopicPinFeed>(element) }.getOrNull()?.target?.let { target ->
            val pinId = target.id.content.toLongOrNull() ?: return@let null
            FeedDisplayItem(
                title = target.title.ifBlank { ContentStrings.pin },
                summary = target.plainContent.ifBlank { target.excerpt.ifBlank { target.content.pinSummaryText() } }.takeIf(String::isNotBlank),
                details = ContentStrings.pinDetails(target.counter.applaud, target.counter.comment),
                feed = null,
                destination = Pin(pinId),
                avatarSrc = target.author.avatarUrl,
                authorName = target.author.name,
            ).also { onDecoded(it, target) }
        }
    }

fun normalizeTopicPagingUrl(rawUrl: String): String? {
    val url = runCatching { Url(rawUrl) }.getOrNull() ?: return null
    if (url.host == "www.zhihu.com" &&
        (url.encodedPath.startsWith("/api/v4/") || url.encodedPath.startsWith("/api/v5.1/"))
    ) {
        return "https://www.zhihu.com${url.encodedPath}" + url.encodedQuery
            .takeIf(String::isNotEmpty)
            ?.let { "?$it" }
            .orEmpty()
    }
    if (url.host != "172.16.201.121" || url.port != 80) return null
    return buildString {
        append("https://www.zhihu.com/api/v4")
        append(url.encodedPath)
        if (url.encodedQuery.isNotEmpty()) append('?').append(url.encodedQuery)
    }
}
