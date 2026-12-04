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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.data.CommentSortOrder
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.SegmentHighlightSpan
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import io.ktor.client.HttpClient
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.util.AttributeKey
import io.ktor.util.collections.ConcurrentMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class RootCommentViewModel(
    content: NavDestination,
    private val initialCommentId: String? = null,
    private val sentenceOnly: Boolean = false,
    /** 精确片段索引与正文快照同源，不是评论接口的引用 map。 */
    var commentSegments: () -> Map<String, SegmentHighlightSpan> = { emptyMap() },
) : BaseCommentViewModel(content) {
    @Serializable
    private data class Counts(
        val totalCounts: Int? = null,
        /**
         * 普通根列表响应的 `counts.segment_comment_counts` 是当前回答或文章的句子评论总数。
         * `www.zhihu.com` 通过 HTTP 请求头 `x-app-version`（10.62.0 或以上）和 `x-app-za` 头值中的
         * `OS=Android` 或 `OS=iOS` 识别句评能力，不使用 URL 查询参数。未声明时该字段可能缺失或返回 0。
         */
        val segmentCommentCounts: Int? = null,
    )

    @Serializable
    private data class SegmentQuote(
        val content: String = "",
    )

    @Serializable
    private data class PageMetadata(
        val counts: Counts? = null,
        val segmentInfos: Map<String, SegmentQuote>? = null,
    )

    /** 普通根和整篇句评共享同一内容的官方计数，不由单段列表或已加载行数推导。 */
    private class SentenceTotal {
        var fromRoot by mutableStateOf<Int?>(null)
        var rootPageSeen = false
        var fromWholeResource by mutableStateOf<Int?>(null)
        var minimum by mutableIntStateOf(0)

        fun exact(floor: Int = minimum): Int? = fromRoot?.takeIf { it > 0 && it >= floor }
            ?: fromWholeResource?.takeIf { it >= floor }
            ?: fromRoot?.takeIf { it == 0 && floor == 0 }

        var countChecked = false
        var wholePageRead: Job? = null
        var probe: Job? = null
    }

    private var countClient: HttpClient? = null
    private var countAccount: ZhihuAccountClient? = null
    private var confirmedTotalCount by mutableStateOf<Int?>(null)
    private var sentenceTotal by mutableStateOf<SentenceTotal?>(null)
    private val sentenceContent = when (content) {
        is Article -> content.type to content.id
        is SegmentCommentHolder -> content.contentId.toLongOrNull()?.takeIf { content.segmentId.isNotBlank() }?.let { id ->
            ArticleType.entries.firstOrNull { it.toString() == content.contentType.removeSuffix("s") }?.let { it to id }
        }
        else -> null
    }

    var rootPageReady by mutableStateOf(false)
        private set

    val totalCommentCount: Int?
        get() = confirmedTotalCount.takeUnless { countAccount?.isCurrent == false }

    /** 只向当前会话提供官方计数；null 是未知，不是服务端的 0。 */
    val sentenceCommentCount: Int?
        get() = if (countAccount?.isCurrent == false) null else sentenceTotal?.exact(sentenceCommentLowerBound)

    /** 不同片段可能重叠；公开正文单段计数、单段根计数和已读句评行只能取最大下界。 */
    val sentenceCommentLowerBound: Int
        get() = if (countAccount?.isCurrent == false) 0 else maxOf(sentenceTotal?.minimum ?: 0, paragraphCommentMinimum())

    var sentenceQuotes by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    override val supportsSorting: Boolean get() = !sentenceOnly && super.supportsSorting

    /** 评论 API 可能不给句评数；正文同源片段的正数可证明有句评，不能拿普通总数或仅有划线代替。 */
    val hasKnownSentenceComments: Boolean get() = sentenceCommentLowerBound > 0

    /** 正文可晚于普通根页到达；只发布同内容的非空证据。 */
    fun updateSentenceEvidence(environment: PaginationEnvironment) {
        val total = sentenceTotal ?: return
        if (countAccount?.isCurrent == false || countClient !== environment.httpClient()) return
        val minimum = paragraphCommentMinimum()
        if (minimum <= total.minimum) return
        total.minimum = minimum
        requestSentenceTotalIfNeeded(environment)
    }

    private fun paragraphCommentMinimum(): Int = knownCommentedSegments().maxOfOrNull { it.value.meta.commentCount } ?: 0

    private fun knownCommentedSegments(): Sequence<Map.Entry<String, SegmentHighlightSpan>> {
        val target = article as? Article ?: return emptySequence()
        return commentSegments().asSequence().filter { (id, span) ->
            id.isNotBlank() &&
                id in span.meta.segIds &&
                span.meta.commentCount > 0 &&
                span.contentId == target.id.toString() &&
                span.contentType?.removeSuffix("s") == target.type.toString()
        }
    }

    /** null 为全回答列表；MAX 仅表示正文已知片段子集读完。 */
    private var segmentFallbackCursor by mutableStateOf<Int?>(null)
    val isUsingSegmentFallback: Boolean
        get() = segmentFallbackCursor != null
    private var segmentFallbackIds: Set<String> = emptySet()

    /** 单段响应的 resource_id 不一定是请求的 segment_id；仅登记本客户端已提交的评论。 */
    private val fallbackSourceIds = mutableStateMapOf<String, String>()

    override val isEnd: Boolean
        get() = commentClosedMessage != null ||
            if (isUsingSegmentFallback) {
                segmentFallbackCursor == Int.MAX_VALUE
            } else {
                super.isEnd
            }

    internal override fun resetForRefresh() {
        super.resetForRefresh()
        segmentFallbackCursor = null
        segmentFallbackIds = emptySet()
        confirmedTotalCount = null
    }

    /** 全回答终止空页仅回退正文已知片段，不推断服务端原因或全量。 */
    private suspend fun fetchFallbackSegments(environment: PaginationEnvironment) {
        var cursor = segmentFallbackCursor ?: return
        val generation = pagingGeneration
        val client = environment.httpClient()
        val visited = mutableSetOf<String>()
        val segmentPath = article.rootCommentUrl.removeSuffix("/root_comment") + "/segment/root_comment"
        while (cursor < segmentFallbackIds.size) {
            val segId = segmentFallbackIds.elementAt(cursor)
            val url = lastPaging?.next ?: "$segmentPath?segment_id=${segId.encodeURLParameter()}&limit=20&offset=&order_by=$orderBy"
            val segmentIds = Url(url).parameters.getAll("segment_id")
            val sameSegmentPage = url.substringBefore("?") == segmentPath && (segmentIds == listOf(segId) || segmentIds == null && lastPaging != null)
            if (!visited.add(url)) throw DisplayFailure { DomainStrings.segmentStalled }
            val json = environment.fetchCommentJson(url, include) ?: throw DisplayFailure { DomainStrings.segmentCommentsFailed }
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || environment.httpClient() !== client) return
            val data = json["data"] as? JsonArray ?: throw DisplayFailure { DomainStrings.segmentMissingData }
            val rawPaging = json["paging"] as? JsonObject ?: throw DisplayFailure { DomainStrings.segmentMissingPaging }
            val terminal = rawPaging["is_end"] == JsonPrimitive(true)
            val paging = ZhihuJson.decodeJson<ZhihuPaging>(
                if (terminal && "next" !in rawPaging) JsonObject(rawPaging + ("next" to JsonPrimitive(""))) else rawPaging,
            )
            if (!paging.isEnd && (paging.next.isBlank() || paging.next == url)) throw DisplayFailure { DomainStrings.segmentStalled }
            val decoded = decodePage(environment, data)
            val previousCount = if (isRefreshPending) 0 else allData.size
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || environment.httpClient() !== client) return
            commitPage(environment, decoded, data, metadata = json) {
                for (dto in if (sameSegmentPage) decoded else emptyList()) {
                    val parent = commentsMap[dto.id]?.item ?: continue
                    if (parent.resourceType != "segment") continue
                    val source = fallbackSourceIds.getOrPut(parent.id) { segId }
                    val root = createCommentItem(parent, article)
                    commentsMap[parent.id] = root
                    for (child in parent.childComments) {
                        fallbackSourceIds[child.id] = source
                        commentsMap[child.id] = createCommentItem(child, root.clickTarget?.article ?: article)
                    }
                }
                if (paging.isEnd) cursor++
                lastPaging = paging.takeUnless { it.isEnd }
                segmentFallbackCursor = if (cursor >= segmentFallbackIds.size) Int.MAX_VALUE else cursor
            }
            if (allData.size > previousCount || isEnd) return
        }
        segmentFallbackCursor = Int.MAX_VALUE
    }

    override fun preparePageMetadata(json: JsonObject): () -> Unit {
        val metadata = ZhihuJson.decodeJson<PageMetadata>(json)
        val quotes = metadata.segmentInfos?.mapValues { Ksoup.parseBodyFragment(it.value.content).text() }
        val commit = super.preparePageMetadata(json)
        return {
            commit()
            if (!sentenceOnly) {
                metadata.counts
                    ?.totalCounts
                    ?.takeIf { it >= 0 }
                    ?.let { confirmedTotalCount = it }
            }
            if (article is SegmentCommentHolder || sentenceOnly && isUsingSegmentFallback) {
                sentenceTotal?.let { it.minimum = maxOf(it.minimum, metadata.counts?.totalCounts ?: 0) }
            }
            if (!sentenceOnly && article is Article) {
                sentenceTotal?.rootPageSeen = true
                metadata.counts?.segmentCommentCounts?.takeIf { it >= 0 }?.let {
                    sentenceTotal?.fromRoot = it
                    if (sentenceTotal?.exact() != null) sentenceTotal?.probe?.cancel()
                }
            }
            if (quotes != null) sentenceQuotes = sentenceQuotes + quotes
        }
    }

    override suspend fun prepareResponse(environment: PaginationEnvironment, data: List<DataHolder.Comment>, rawData: JsonArray): () -> Unit {
        val commit = super.prepareResponse(environment, data, rawData)
        val bodyMinimum = paragraphCommentMinimum()
        return {
            if (isRefreshPending) {
                sentenceQuotes = emptyMap()
                fallbackSourceIds.clear()
            }
            commit()
            sentenceTotal?.let { total ->
                val rows = when {
                    rawData.isEmpty() || !sentenceOnly && article !is SegmentCommentHolder -> 0
                    !sentenceOnly && initialCommentId != null -> data.distinctBy { it.id }.size
                    else -> allData.size
                }
                total.minimum = maxOf(total.minimum, bodyMinimum, rows)
            }
        }
    }

    private var initialCommentLoaded = false
    var initialChildComment by mutableStateOf<DataHolder.Comment?>(null)
        private set

    internal data class ResolvedCommentAnchor(
        val target: DataHolder.Comment,
        val root: DataHolder.Comment,
    )

    companion object {
        private val sentenceTotals = AttributeKey<ConcurrentMap<Pair<ArticleType, Long>, SentenceTotal>>("ZhihuSentenceCommentTotals")
    }

    private val orderBy: String
        get() = if (!supportsSorting || sortOrder == CommentSortOrder.SCORE) "score" else "ts"

    private fun wholeSentenceUrl(limit: Int): String {
        val (type, id) = requireNotNull(sentenceContent)
        return "https://www.zhihu.com/api/v4/comment_v5/${type}s/$id/segment_comment?order_by=score&limit=$limit&offset="
    }

    override val initialUrl: String
        get() {
            if (sentenceOnly) return wholeSentenceUrl(20)
            val baseUrl = article.rootCommentUrl
            val separator = if ('?' in baseUrl) "&" else "?"
            return "$baseUrl${separator}order_by=$orderBy"
        }

    override fun loadMore(environment: PaginationEnvironment) {
        val client = environment.httpClient()
        if (countClient !== client) {
            if (countClient != null) {
                rootPageReady = false
                fallbackSourceIds.clear()
                resetForRefresh()
            }
            countClient = client
            countAccount = environment.accountClient
            sentenceTotal = sentenceContent?.let { target ->
                client.attributes
                    .computeIfAbsent(sentenceTotals) { ConcurrentMap() }
                    .computeIfAbsent(target) { SentenceTotal() }
            }
        }
        super.loadMore(environment)
    }

    /**
     * 普通根列表的 segment_comment_counts 与整篇句评列表的 total_counts 都表示全篇句评数。
     * 单段计数及已加载行数只能给出下界，不能覆盖整篇计数。
     */
    private fun responseCounts(json: JsonObject): Counts? {
        if (json["error"] != null && json["error"] != JsonNull) return null
        val counts = json["counts"] as? JsonObject ?: return Counts()
        return ZhihuJson.decodeJson<Counts>(counts)
    }

    override suspend fun fetchFeeds(environment: PaginationEnvironment) {
        if (sentenceOnly) {
            if (isUsingSegmentFallback) {
                fetchFallbackSegments(environment)
                requestSentenceTotalIfNeeded(environment)
                return
            }
            val generation = pagingGeneration
            val client = environment.httpClient()
            val url = resolvePageUrl()
            val total = sentenceTotal
            val reading = Job()
            total?.wholePageRead = reading
            val json: JsonObject
            val data: JsonArray
            val paging: ZhihuPaging
            try {
                json = environment.fetchCommentJson(url, include) ?: throw DisplayFailure { DomainStrings.segmentCommentsFailed }
                currentCoroutineContext().ensureActive()
                if (generation != pagingGeneration || !environment.accountClient.isCurrent || environment.httpClient() !== client) return
                /** 全回答终止空态使用 data=null。 */
                data = when (val value = json["data"]) {
                    JsonNull -> JsonArray(emptyList())
                    is JsonArray -> value
                    else -> throw DisplayFailure { DomainStrings.segmentMissingData }
                }
                val rawPaging = json["paging"] as? JsonObject ?: throw DisplayFailure { DomainStrings.segmentMissingPaging }
                val terminal = rawPaging["is_end"] == JsonPrimitive(true)
                paging = ZhihuJson.decodeJson<ZhihuPaging>(
                    if (terminal && "next" !in rawPaging) JsonObject(rawPaging + ("next" to JsonPrimitive(""))) else rawPaging,
                )
                if (!paging.isEnd && (paging.next.isBlank() || paging.next == url)) throw DisplayFailure { DomainStrings.segmentStalled }
                responseCounts(json)?.let { counts ->
                    total?.countChecked = true
                    counts.totalCounts?.takeIf { it >= sentenceCommentLowerBound && (it > 0 || data.isEmpty()) }?.let { count ->
                        total?.fromWholeResource = count
                    }
                }
            } finally {
                if (total != null && total.wholePageRead === reading) total.wholePageRead = null
                reading.complete()
            }
            if (data.isEmpty() && paging.isEnd && lastPaging == null && (!hasLoaded || isRefreshPending)) {
                segmentFallbackIds = knownCommentedSegments().map { it.key }.toSet()
                if (segmentFallbackIds.isNotEmpty()) {
                    segmentFallbackCursor = 0
                    fetchFallbackSegments(environment)
                    requestSentenceTotalIfNeeded(environment)
                    return
                }
            }
            val decoded = decodePage(environment, data)
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || environment.httpClient() !== client) return
            commitPage(environment, decoded, data, paging, json)
            requestSentenceTotalIfNeeded(environment)
            return
        }
        val firstPage = lastPaging == null
        val generation = pagingGeneration
        val client = environment.httpClient()
        val account = environment.accountClient

        fun isCurrentPage() = generation == pagingGeneration && account.isCurrent && environment.httpClient() === client
        if (article is Article && countClient !== client) return
        if (!initialCommentLoaded && initialCommentId != null) {
            initialCommentLoaded = true
            try {
                /** 列表忽略 anchor_comment_id，先由详情定位根评论；https://github.com/zly2006/zhihu-plus-plus/issues/569 */
                val resolvedAnchor = resolveCommentAnchor(initialCommentId, environment)
                currentCoroutineContext().ensureActive()
                if (!isCurrentPage()) return
                initialChildComment = resolvedAnchor.target.takeIf { it.id != resolvedAnchor.root.id }
                commitPage(
                    environment = environment,
                    data = listOf(resolvedAnchor.root),
                    rawData = JsonArray(emptyList()),
                )
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                AppLog.e("RootCommentViewModel", "Failed to resolve comment anchor", error)
            }
        }
        currentCoroutineContext().ensureActive()
        if (!isCurrentPage()) return
        super.fetchFeeds(environment)
        if (firstPage && hasLoaded && !isLoading && errorMessage == null && isCurrentPage()) rootPageReady = true
        if (isCurrentPage() && errorMessage == null) requestSentenceTotalIfNeeded(environment)
    }

    private fun requestSentenceTotalIfNeeded(environment: PaginationEnvironment) {
        val total = sentenceTotal ?: return
        if (!total.rootPageSeen || total.exact() != null || total.countChecked || total.probe != null || commentClosedMessage != null) return
        val client = countClient
        val account = countAccount

        fun isCurrent() = account?.isCurrent != false && environment.httpClient() === client
        val probe = viewModelScope.launch(start = CoroutineStart.LAZY) {
            total.wholePageRead?.join()
            if (total.countChecked || total.exact() != null || !isCurrent()) return@launch
            val count = try {
                environment.fetchCommentJson(wholeSentenceUrl(1), include = "")?.let(::responseCounts)?.totalCounts
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            currentCoroutineContext().ensureActive()
            if (isCurrent()) {
                total.countChecked = true
                if (count != null && count >= total.minimum && total.exact() == null) total.fromWholeResource = count
            }
        }
        total.probe = probe
        probe.invokeOnCompletion { total.probe = null }
        probe.start()
    }

    internal suspend fun resolveCommentAnchor(
        commentId: String,
        environment: ZhihuApiEnvironment,
    ): ResolvedCommentAnchor {
        val target = environment
            .fetchJson(
                "https://www.zhihu.com/api/v4/comment_v5/comment/$commentId",
                "",
            )?.let { ZhihuJson.decodeJson<DataHolder.Comment>(it) }
            ?: error("Comment $commentId was not found")
        val rootCommentId = target.replyRootCommentId
            ?.takeIf { it.isNotBlank() && it != target.id }
            ?: return ResolvedCommentAnchor(target = target, root = target)
        val root = environment
            .fetchJson(
                "https://www.zhihu.com/api/v4/comment_v5/comment/$rootCommentId",
                "",
            )?.let { ZhihuJson.decodeJson<DataHolder.Comment>(it) }
            ?: error("Root comment $rootCommentId was not found")
        return ResolvedCommentAnchor(target = target, root = root)
    }

    override fun createCommentItem(comment: DataHolder.Comment, article: NavDestination): CommentItem {
        val sourceId = fallbackSourceIds[comment.id]
        val segmentId = sourceId ?: comment.resourceId.takeIf { comment.resourceType == "segment" }
        val span = segmentId?.takeIf { countAccount?.isCurrent != false }?.let { commentSegments()[it] }
        val sameContent = span != null &&
            when (article) {
                is Article -> span.contentId == article.id.toString() && span.contentType?.removeSuffix("s") == article.type.toString()
                is SegmentCommentHolder -> span.contentId == article.contentId && span.contentType?.removeSuffix("s") == article.contentType.removeSuffix("s")
                else -> false
            }
        val target = if (sameContent &&
            segmentId in span.meta.segIds &&
            span.contentId != null &&
            span.contentType != null &&
            !span.paragraphId.isNullOrBlank() &&
            span.startOffset != null &&
            span.endOffset != null
        ) {
            SegmentCommentHolder(
                contentId = span.contentId,
                contentType = span.contentType,
                segmentId = segmentId,
                segmentContent = span.displayText,
                paragraphId = span.paragraphId,
                startOffset = span.startOffset,
                endOffset = span.endOffset,
            )
        } else if (sourceId != null) {
            this.article
        } else {
            article
        }
        val clickTarget = CommentHolder(comment.id, target)
        val commentItem = CommentItem(comment, clickTarget)
        return commentItem
    }
}
