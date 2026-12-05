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

package com.github.zly2006.zhihu.viewmodel.comment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.viewmodel.confirmedLike
import com.github.zly2006.zhihu.viewmodel.zhihuFetchFailureMessage
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.request
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.util.AttributeKey
import io.ktor.util.collections.ConcurrentMap
import io.ktor.util.toMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class CommentForward(
    val id: String,
    val router: String? = null,
    val title: String? = null,
    val summary: String? = null,
    val author: Author? = null,
    val contentEndInfo: EndInfo? = null,
    val images: List<Image>? = null,
    val video: Video? = null,
    val comments: Comments? = null,
    val reaction: Reaction? = null,
) {
    @Serializable
    data class Author(
        val name: String? = null,
        val avatarUrl: String? = null,
        val id: String? = null,
        val urlToken: String? = null,
    ) {
        val image: String?
            get() = avatarUrl?.let { value ->
                if (value.isNotEmpty() && value.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }) {
                    "https://picx.zhimg.com/${value}_l.jpg"
                } else {
                    mediaUrl(value)
                }
            }
    }

    @Serializable
    data class EndInfo(
        val publishTime: Long? = null,
        val ipInfo: String? = null,
    )

    @Serializable
    data class Image(
        val url: String? = null,
        val width: Int? = null,
        val height: Int? = null,
    ) {
        val imageUrl: String? get() = url?.let(::mediaUrl)
    }

    @Serializable
    data class Video(
        val coverUrl: String? = null,
        val width: Int? = null,
        val height: Int? = null,
    ) {
        val imageUrl: String? get() = coverUrl?.let(::mediaUrl)
    }

    @Serializable
    data class Reaction(
        val statistics: Statistics? = null,
        val relation: Relation? = null,
    ) {
        @Serializable
        data class Statistics(
            val upVoteCount: Int? = null,
        )

        @Serializable
        data class Relation(
            val vote: String? = null,
        )
    }

    @Serializable
    data class Comments(
        val count: Int? = null,
        val list: List<Preview>? = null,
    )

    @Serializable
    data class Preview(
        val id: String? = null,
        val content: String? = null,
        val author: Author? = null,
        val authorTag: JsonElement? = null,
        val commentTag: List<Tag>? = null,
        val createdTime: Long? = null,
        val liked: Boolean? = null,
        val likeCount: Int? = null,
    ) {
        /** 评论 ID 不取条目或 router 的 ID；缺失、零和非数字不能成为操作目标。 */
        val commentId: String?
            get() = id?.takeIf { it.isNotEmpty() && it.all { ch -> ch in '0'..'9' } && it.any { ch -> ch != '0' } }

        /** 转发预览的作者标签既可能是单个对象，也可能是数组。 */
        val authorLabels: List<String>
            get() = (authorTag as? JsonArray ?: listOfNotNull(authorTag)).mapNotNull {
                ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
            }

        @Serializable
        data class Tag(
            val type: String? = null,
            val text: String? = null,
        )
    }

    /** 回复和赞归属于转发想法的条目 ID，不能用详情 router 中的 ID 替代。 */
    val commentPin: Pin? get() = pinId(id)?.let { Pin(it) }

    /** 缺少关系不等于未赞；未知关系只展示，不能猜测下一次写入动作。 */
    val isLiked: Boolean?
        get() = when (reaction?.relation?.vote?.lowercase()) {
            "up" -> true
            "neutral", "down" -> false
            else -> null
        }

    /** 仅已见证的想法链接可进入原生页；条目 ID 与导航目标彼此独立。 */
    val destination: Pin?
        get() {
            val prefix = "https://www.zhihu.com/pin/"
            if (router == null || !router.startsWith(prefix)) return null
            return pinId(router.substring(prefix.length))?.let { Pin(it) }
        }

    companion object {
        private fun pinId(token: String) = token.takeIf { it.all { char -> char in '0'..'9' } }?.toLongOrNull()?.takeIf { it > 0 }

        /** 图片不借用账号凭据；只接受无用户信息的知乎图片 CDN 地址。 */
        private fun mediaUrl(value: String): String? {
            if (!value.startsWith("https://") && !value.startsWith("http://")) return null
            if (value.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) return null
            val url = runCatching { Url(value) }.getOrNull() ?: return null
            return value.takeIf {
                url.port == url.protocol.defaultPort &&
                    url.user == null &&
                    url.password == null &&
                    (url.host == "zhimg.com" || url.host.endsWith(".zhimg.com"))
            }
        }
    }
}

@Serializable
private data class ForwardPage(
    val data: List<CommentForward>,
    val paging: Paging,
) {
    @Serializable
    data class Paging(
        val isEnd: Boolean,
        val next: String? = null,
    )
}

@Serializable
private data class ForwardTabResponse(
    val data: ForwardTab,
)

@Serializable
data class ForwardTab(
    val isShowTab: Boolean,
    val count: Int,
)

private const val FORWARD_PATH = "/unify-consumption/forward/list"

/** 缓存归当前客户端；服务端独立提供页签可见性和总数，不用列表行数推断。 */
class CommentForwardList private constructor(
    private val account: ZhihuAccountClient,
    private val contentType: String,
    private val contentToken: String,
) {
    private val firstUrl = "https://api.zhihu.com$FORWARD_PATH?content_type=$contentType&content_token=$contentToken"
    private var nextUrl: String? by mutableStateOf(firstUrl)
    private val pages = Mutex()
    private val tabRequest = Mutex()
    private var pageGeneration = 0
    private var refreshFailed = false
    var tab by mutableStateOf<ForwardTab?>(null)
        private set
    private var tabFailure by mutableStateOf<(() -> String)?>(null)
    val tabError: String? get() = tabFailure?.invoke()
    private val visited = mutableSetOf<Map<String, List<String>>>()
    private val ids = mutableSetOf<String>()

    var items by mutableStateOf(emptyList<CommentForward>())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var isRefreshing by mutableStateOf(false)
        private set
    private var failure by mutableStateOf<(() -> String)?>(null)
    val errorMessage: String? get() = failure?.invoke()
    val isEnd: Boolean get() = nextUrl == null

    private val pendingLikes = mutableStateMapOf<String, Unit>()

    /**
     * 界面可能仍持有刷新前的等值对象，按 ID 对应当前列表条目；返回操作键与当前点赞状态。
     * 已不在列表中的条目、缺少评论 ID 和未知关系均不可写入。
     */
    private fun likeTarget(forward: CommentForward, preview: CommentForward.Preview?): Pair<String, Boolean>? {
        val row = items.firstOrNull { it.id == forward.id } ?: return null
        return if (preview == null) {
            val pin = row.commentPin ?: return null
            "pin:${pin.id}" to (row.isLiked ?: return null)
        } else {
            val id = preview.commentId ?: return null
            val current = row.comments?.list?.firstOrNull { it.commentId == id } ?: return null
            "comment:$id" to (current.liked ?: return null)
        }
    }

    /** 与其他列表一致，刷新期间仍可点赞；只拦截请求中的同一目标、只读页和无法对应当前条目的目标。 */
    fun canToggleLike(forward: CommentForward, preview: CommentForward.Preview? = null, readOnly: Boolean): Boolean = account.sessionLock.withLock {
        if (readOnly || !account.isCurrent) return@withLock false
        val (key, _) = likeTarget(forward, preview) ?: return@withLock false
        key !in pendingLikes
    }

    /**
     * 成功后按 ID 回写当前条目，期间刷新替换的列表同样生效；条目已是目标状态（刷新取到了新结果）时不重复计数。
     * 点赞数只以 reaction.statistics.up_vote_count 为准，回执只用于确认成功。返回可展示的失败，取消不当成业务失败。
     */
    suspend fun toggleLike(forward: CommentForward, preview: CommentForward.Preview? = null, readOnly: Boolean): String? {
        currentCoroutineContext().ensureActive()
        val (key, liked) = account.sessionLock.withLock {
            if (!canToggleLike(forward, preview, readOnly)) return@withLock null
            val (key, current) = requireNotNull(likeTarget(forward, preview))
            pendingLikes[key] = Unit
            key to !current
        } ?: return null

        fun updatedCount(count: Int?): Int? = count?.let { (it.toLong() + if (liked) 1 else -1).coerceIn(0, Int.MAX_VALUE.toLong()).toInt() }
        try {
            if (!account.load().login) throw ZhihuLoginRequiredException()
            val url = if (preview == null) {
                "https://www.zhihu.com/api/v4/pins/${requireNotNull(forward.commentPin).id}/voters/up"
            } else {
                "https://www.zhihu.com/api/v4/comments/${requireNotNull(preview.commentId)}/like"
            }
            val method = if (liked) HttpMethod.Post else HttpMethod.Delete
            account.request(url, method).confirmedLike(url, method, requireBody = preview == null)
            currentCoroutineContext().ensureActive()
            account.sessionLock.withLock {
                if (!account.isCurrent) return@withLock
                items = items.map { row ->
                    if (row.id != forward.id) return@map row
                    if (preview == null) {
                        if (row.isLiked == liked) return@map row
                        val reaction = row.reaction ?: CommentForward.Reaction()
                        row.copy(
                            reaction = reaction.copy(
                                statistics = (reaction.statistics ?: CommentForward.Reaction.Statistics()).let {
                                    it.copy(upVoteCount = updatedCount(it.upVoteCount))
                                },
                                relation = CommentForward.Reaction.Relation(if (liked) "up" else "neutral"),
                            ),
                        )
                    } else {
                        val comments = row.comments ?: return@map row
                        val list = comments.list ?: return@map row
                        row.copy(
                            comments = comments.copy(
                                list = list.map { comment ->
                                    if (comment.commentId != preview.commentId || comment.liked == liked) {
                                        comment
                                    } else {
                                        comment.copy(liked = liked, likeCount = updatedCount(comment.likeCount))
                                    }
                                },
                            ),
                        )
                    }
                }
            }
            return null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return if (account.isCurrent) zhihuFetchFailureMessage(error) else null
        } finally {
            account.sessionLock.withLock { pendingLikes.remove(key) }
        }
    }

    /** 普通面板只读计数；isShowTab=true 且 count=0 仍是有效的空转发页签。 */
    suspend fun loadTab(refresh: Boolean = false) = tabRequest.withLock {
        if (!account.isCurrent || (!refresh && (tab != null || tabFailure != null))) return@withLock
        val generation = pageGeneration
        tabFailure = null
        try {
            val url = "https://api.zhihu.com/unify-consumption/forward/count?content_type=$contentType&content_token=$contentToken"
            val result = ZhihuJson.decodeJson<ForwardTabResponse>(fetch(url)).data
            currentCoroutineContext().ensureActive()
            require(result.count >= 0)
            if (tab != result) {
                pages.withLock {
                    currentCoroutineContext().ensureActive()
                    if (account.isCurrent && generation == pageGeneration) {
                        if (items.isEmpty()) {
                            ids.clear()
                            visited.clear()
                            nextUrl = firstUrl
                            failure = null
                            refreshFailed = false
                        }
                        tab = result
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (account.isCurrent && generation == pageGeneration) {
                tabFailure = { (error as? DisplayFailure)?.message ?: DomainStrings.forwardUnreadable }
            }
        }
    }

    suspend fun loadFirstPage() {
        if (isLoading) return
        val generation = pageGeneration
        pages.withLock {
            if (generation == pageGeneration && tab?.isShowTab == true && items.isEmpty() && errorMessage == null) readPage()
        }
    }

    suspend fun loadMore() {
        if (isLoading) return
        val generation = pageGeneration
        val requested = nextUrl ?: return
        pages.withLock { if (generation == pageGeneration && nextUrl == requested) readPage() }
    }

    /** 刷新成功才替换整页；已发出的续页即使迟到，也不能回写这一轮状态。 */
    suspend fun refresh() {
        currentCoroutineContext().ensureActive()
        val generation = account.sessionLock.withLock {
            if (isRefreshing || tab?.isShowTab != true || !account.isCurrent) return@withLock null
            isRefreshing = true
            isLoading = true
            failure = null
            ++pageGeneration
        } ?: return
        try {
            pages.withLock { readPage(refresh = true, generation = generation) }
        } finally {
            if (generation == pageGeneration) {
                isLoading = false
                isRefreshing = false
            }
        }
    }

    suspend fun retry() {
        if (refreshFailed) refresh() else loadMore()
    }

    /** 空的非终页不能证明没有转发；在面板协程内续读到首条或终页，取消不算失败。 */
    private suspend fun readPage(refresh: Boolean = false, generation: Int = pageGeneration) {
        if ((!refresh && isEnd) || tab?.isShowTab != true || !account.isCurrent || generation != pageGeneration) return
        var url = (if (refresh) firstUrl else nextUrl) ?: return
        val pageIds = if (refresh) mutableSetOf<String>() else ids.toMutableSet()
        val pageVisited = if (refresh) mutableSetOf<Map<String, List<String>>>() else visited.toMutableSet()
        isLoading = true
        failure = null
        try {
            while (account.isCurrent && generation == pageGeneration) {
                currentCoroutineContext().ensureActive()
                val json = fetch(url)
                currentCoroutineContext().ensureActive()
                if (!account.isCurrent || generation != pageGeneration) return
                val page = ZhihuJson.decodeJson<ForwardPage>(json)
                require(page.data.all { it.id.isNotBlank() })
                val next = page.paging.next.takeUnless { page.paging.isEnd }
                if (!page.paging.isEnd) {
                    if (next.isNullOrBlank()) throw DisplayFailure { DomainStrings.forwardMissingNext }
                    val parsed = Url(next)
                    val query = parsed.parameters.toMap()
                    val validPage =
                        next.startsWith("https://") &&
                            parsed.protocol == URLProtocol.HTTPS &&
                            parsed.host == "api.zhihu.com" &&
                            parsed.port == 443 &&
                            parsed.user == null &&
                            parsed.password == null &&
                            parsed.encodedPath == FORWARD_PATH &&
                            '#' !in next &&
                            next.none { it.isWhitespace() || it.isISOControl() || it == '\\' } &&
                            query["content_type"] == listOf(contentType) &&
                            query["content_token"] == listOf(contentToken) &&
                            query["cursor"]?.size == 1 &&
                            query["delivered_count"]?.size == 1
                    if (!validPage) throw DisplayFailure { DomainStrings.forwardInvalidNext }
                    /** 游标是不透明的；参数换序不是前进，也不能从 delivered_count 推断数量关系。 */
                    if (!pageVisited.add(query)) throw DisplayFailure { DomainStrings.forwardStalled }
                }
                val added = page.data.filter { pageIds.add(it.id) }
                if (added.isNotEmpty() || next == null) {
                    account.sessionLock.withLock {
                        if (!account.isCurrent || generation != pageGeneration) return@withLock
                        ids.clear()
                        ids.addAll(pageIds)
                        visited.clear()
                        visited.addAll(pageVisited)
                        nextUrl = next
                        items = if (refresh) added else items + added
                        refreshFailed = false
                    }
                    return
                }
                url = next
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (account.isCurrent && generation == pageGeneration) {
                refreshFailed = refresh
                failure = { (error as? IllegalStateException)?.message ?: DomainStrings.forwardUnreadable }
            }
        } finally {
            if (generation == pageGeneration) isLoading = false
        }
    }

    private suspend fun fetch(url: String) = account.withAuthenticatedClient { client, _ ->
        val response = client.get(url)
        val status = response.status
        if (!status.isSuccess()) throw DisplayFailure { DomainStrings.forwardLoadHttp(status.value) }
        if (response.request.url != Url(url)) throw DisplayFailure { DomainStrings.forwardTargetMismatch }
        response.body<JsonObject>().also { json ->
            if (json["error"] != null && json["error"] != JsonNull) throw DisplayFailure { DomainStrings.forwardLoadFailed }
        }
    }

    companion object {
        private val lists = AttributeKey<ConcurrentMap<Pair<String, String>, CommentForwardList>>("ZhihuContentForwardLists")

        fun forContent(content: NavDestination, account: ZhihuAccountClient): CommentForwardList? {
            val (type, id) = when (content) {
                is Article -> content.type.toString() to content.id
                is Pin -> "pin" to content.id
                else -> return null
            }
            if (id <= 0) return null
            val token = id.toString()
            return account.sessionLock.withLock {
                if (!account.isCurrent) return@withLock null
                val client = account.httpClient()
                client.attributes
                    .computeIfAbsent(lists) { ConcurrentMap() }
                    .computeIfAbsent(type to token) { CommentForwardList(account, type, token) }
            }
        }
    }
}
