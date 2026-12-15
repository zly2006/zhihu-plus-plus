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

package com.github.zly2006.zhihu.viewmodel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.account.ZhihuLoginRequiredException
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.HttpFailureKind
import com.github.zly2006.zhihu.data.HttpFailureRecord
import com.github.zly2006.zhihu.data.OfficialBadge
import com.github.zly2006.zhihu.data.SegmentInfoParagraph
import com.github.zly2006.zhihu.data.VoteUpState
import com.github.zly2006.zhihu.data.ZhihuCollection
import com.github.zly2006.zhihu.data.classifyHttpFailure
import com.github.zly2006.zhihu.data.fetchZhihuContentDetail
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.AnswerNavigator
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CollectionAnswerNavigator
import com.github.zly2006.zhihu.navigation.PaginationInfoNavigator
import com.github.zly2006.zhihu.navigation.QuestionAnswerNavigator
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.HttpStatusException
import com.github.zly2006.zhihu.util.applySegmentInfosToHtml
import com.github.zly2006.zhihu.util.buildSegmentTextParts
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.viewmodel.comment.SegmentCommentEvents
import io.ktor.client.HttpClient
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlin.collections.Collection

class ArticleViewModel(
    private val article: Article,
    val httpClient: HttpClient?,
    val visit: ArticleVisitState,
    private val userMessages: UserMessageSink = object : UserMessageSink {
        override fun showShortMessage(message: String) = Unit
    },
) : ViewModel() {
    var permissionRequestCount by mutableIntStateOf(0)
    var title by mutableStateOf(article.title.takeUnless { it == "loading..." }.orEmpty())
    var authorId by mutableStateOf(article.authorId)
    var authorUrlToken by mutableStateOf(article.authorUrlToken)
    var authorName by mutableStateOf(article.authorName.takeUnless { it == "loading..." }.orEmpty())
    var authorBio by mutableStateOf(article.authorBio.takeUnless { it == "loading..." }.orEmpty())
    var authorAvatarSrc by mutableStateOf(article.avatarSrc.orEmpty())
    var authorBadge by mutableStateOf<OfficialBadge?>(null)
    var authorIsFollowing by mutableStateOf(false)
    var authorIsSelf by mutableStateOf(false)
    var authorFollowChanging by mutableStateOf(false)
        private set
    val canFollowAuthor: Boolean
        get() = hasLoaded && httpClient != null && authorUrlToken.isNotBlank() && !authorIsSelf

    var previewHtml = article.previewHtml.also { article.previewHtml = null }
        private set
    var content by mutableStateOf("")
    var sourceContent by mutableStateOf<String?>(null)
        private set
    var segmentCommentSnapshot by mutableStateOf<SegmentCommentEvents.Snapshot?>(null)
        private set

    /** 引用索引来自同一响应元数据，不能从跳过富格式段落的注入 HTML 反推。 */
    var segmentInfos by mutableStateOf<Collection<SegmentInfoParagraph>>(emptySet())
        private set

    val commentSegments by derivedStateOf {
        segmentInfos
            .flatMap { paragraph ->
                buildSegmentTextParts(
                    text = paragraph.text,
                    marks = paragraph.marks,
                    contentId = article.id.toString(),
                    contentType = article.type.toString(),
                    paragraphId = paragraph.pid,
                ).mapNotNull { it.highlight }
            }.flatMap { span ->
                span.meta.segIds
                    .filter(String::isNotBlank)
                    .map { it to span }
            }.groupBy({ it.first }, { it.second })
            .mapValues { (_, fragments) ->
                fragments.first().copy(
                    displayText = buildString {
                        var previousParagraphId: String? = null
                        fragments.forEach { span ->
                            if (isNotEmpty() && span.paragraphId != previousParagraphId) append("\n\n")
                            append(span.text)
                            previousParagraphId = span.paragraphId
                        }
                    },
                )
            }
    }
    var attachment by mutableStateOf<JsonElement?>(null)
    val hasBody: Boolean get() = content.isNotBlank() || attachment != null

    private enum class LoadState { Idle, Loading, Refreshing }

    private var loadState by mutableStateOf(LoadState.Idle)
    val isLoading: Boolean get() = loadState != LoadState.Idle
    val isRefreshing: Boolean get() = loadState == LoadState.Refreshing
    val isVoting: Boolean get() = voteController.isVoting
    val canVote: Boolean get() = httpClient != null && hasLoaded && !isLoading && !isVoting
    val canLoadArticle: Boolean get() = httpClient != null && !isLoading && !isLoadingFullContent && !isVoting
    private var loadErrorText by mutableStateOf<(() -> String)?>(null)
    val loadError: String? get() = loadErrorText?.invoke()
    var hasLoaded by mutableStateOf(httpClient == null)
        private set

    /** 当前回答已登记到切换导航并完成相邻预取；缓存预填只负责呈现，不代表已接入。 */
    private var answerNavigationAttached = false
    private var canLoadFullContent by mutableStateOf(false)
    val paidContentActionVisible: Boolean
        get() = canLoadFullContent && article.type == ArticleType.Answer
    var isLoadingFullContent by mutableStateOf(false)
        private set
    private var fullContentAnchor: String? = null
    var voteUpCount by mutableIntStateOf(0)
    var commentCount by mutableIntStateOf(0)
    var voteUpState by mutableStateOf(VoteUpState.Neutral)
    var votersTotal by mutableIntStateOf(0)
        private set
    val voters = VotersPageState("https://www.zhihu.com/api/v4/answers/${article.id}/upvoters?limit=10&offset=0")
    var votersSocialText by mutableStateOf("")
        private set
    var questionId by mutableLongStateOf(article.questionId)
    var answerNextIds by mutableStateOf<List<Long>>(emptyList())
        private set
    var collections = mutableStateListOf<ZhihuCollection>()
    var updatedAt by mutableLongStateOf(0L)
    var createdAt by mutableLongStateOf(0L)
    var ipInfo by mutableStateOf<String?>(null)
    var endorsements by mutableStateOf<List<DataHolder.AnswerEndorsementDisplay>>(emptyList())
    var topics by mutableStateOf<List<DataHolder.Topic>>(emptyList())
    var endorsementTexts: List<String>
        get() = endorsements.map { endorsement -> endorsement.text }
        set(value) {
            endorsements = value.map { text -> DataHolder.AnswerEndorsementDisplay(text = text) }
        }
    private var exportSourceContent: DataHolder.Content? = null

    private val exportController = ArticleExportController(
        article = article,
        httpClient = httpClient,
        userMessages = userMessages,
        exportSourceContent = { exportSourceContent },
        onPermissionRequested = { permissionRequestCount++ },
        titleValue = { title },
        contentValue = { content },
        authorNameValue = { authorName },
        authorBioValue = { authorBio },
    )

    val summary = ArticleAiSummaryController(
        article = article,
        httpClient = httpClient,
        scope = { viewModelScope },
        readTitle = { title },
    )

    val aigc = ArticleAigcController(
        article = article,
        userMessages = userMessages,
        scope = { viewModelScope },
        titleValue = { title },
        contentValue = { content },
        updatedAtValue = { updatedAt },
        createdAtValue = { createdAt },
        authorIdValue = { authorId },
        authorUrlTokenValue = { authorUrlToken },
        authorNameValue = { authorName },
    )

    private val collectionsController = ArticleCollectionsController(
        article = article,
        httpClient = httpClient,
        userMessages = userMessages,
        scope = { viewModelScope },
        collectionsValue = { collections },
    )

    private val voteController = ArticleVoteController(
        article = article,
        userMessages = userMessages,
        scope = { viewModelScope },
        voters = voters,
        voteUpStateState = ::voteUpState,
        voteUpCountState = ::voteUpCount,
        votersTotalState = ::votersTotal,
        votersSocialTextState = ::votersSocialText,
    )

    private val authorFollowController = ArticleAuthorFollowController(
        httpClient = httpClient,
        userMessages = userMessages,
        scope = { viewModelScope },
        canFollowAuthor = { canFollowAuthor },
        authorUrlTokenValue = { authorUrlToken },
        authorIsFollowingState = ::authorIsFollowing,
        authorFollowChangingState = ::authorFollowChanging,
    )

    data class CachedAnswerContent(
        val article: Article,
        val title: String,
        val authorName: String,
        val authorBio: String,
        val authorAvatarUrl: String,
        val authorId: String = "",
        val authorUrlToken: String = "",
        val authorIsFollowing: Boolean = false,
        val authorIsSelf: Boolean = false,
        val exportSourceContent: DataHolder.Content? = null,
        val authorBadge: OfficialBadge? = null,
        val content: String,
        val voteUpCount: Int,
        val commentCount: Int,
        val createdAt: Long = 0L,
        val updatedAt: Long = 0L,
        val ipInfo: String? = null,
        val endorsements: List<DataHolder.AnswerEndorsementDisplay> = emptyList(),
        val sourceLabel: String = DomainStrings.thisQuestion,
        val sourceContent: String? = content,
        val segmentCommentSnapshot: SegmentCommentEvents.Snapshot? = null,
        val segmentInfos: Collection<SegmentInfoParagraph> = emptySet(),
        /** 为空时由详情元数据推导；明确 false 保留全文已加载后的状态。 */
        val canLoadFullContent: Boolean? = null,
        /** 预取沿用详情，已访问的回答保留此后确认过的投票及赞同者总数。 */
        val voteUpState: VoteUpState = when (exportSourceContent) {
            is DataHolder.Answer -> VoteUpState.from(exportSourceContent.reaction?.relation?.vote)
            is DataHolder.Article -> VoteUpState.from(exportSourceContent.reaction?.relation?.vote)
            else -> VoteUpState.Neutral
        },
        val votersTotal: Int = voteUpCount,
    ) {
        val endorsementTexts: List<String>
            get() = endorsements.map { endorsement -> endorsement.text }
    }

    fun toCachedContent(sourceLabel: String = DomainStrings.thisQuestion): CachedAnswerContent = CachedAnswerContent(
        article = article,
        title = title,
        authorName = authorName,
        authorBio = authorBio,
        authorAvatarUrl = authorAvatarSrc,
        authorId = authorId,
        authorUrlToken = authorUrlToken,
        authorIsFollowing = authorIsFollowing,
        authorIsSelf = authorIsSelf,
        exportSourceContent = exportSourceContent,
        authorBadge = authorBadge,
        content = content,
        voteUpCount = voteUpCount,
        voteUpState = voteUpState,
        votersTotal = votersTotal,
        commentCount = commentCount,
        createdAt = createdAt,
        updatedAt = updatedAt,
        ipInfo = ipInfo,
        endorsements = endorsements,
        sourceLabel = sourceLabel,
        sourceContent = sourceContent,
        segmentCommentSnapshot = segmentCommentSnapshot,
        segmentInfos = segmentInfos,
        canLoadFullContent = canLoadFullContent,
    )

    /** 缓存回答成为当前阅读页时补记一次；预取和占位预览仍走普通加载，不在这里写。 */
    suspend fun recordCachedVisit(environment: ContentOpenEnvironment) {
        if (content.isBlank()) return
        visit.recordOpen {
            environment.recordHistoryVisit(
                Article(
                    id = article.id,
                    type = article.type,
                    title = title,
                    authorName = authorName,
                    authorBio = authorBio,
                    avatarSrc = authorAvatarSrc,
                    authorId = authorId,
                    authorUrlToken = authorUrlToken,
                    questionId = questionId,
                ),
            )
            environment.recordContentOpenEvent(article, questionId.takeIf { it != 0L })
        }
    }

    fun seedFromCached(cached: CachedAnswerContent) {
        title = cached.title
        authorName = cached.authorName
        authorBio = cached.authorBio
        authorAvatarSrc = cached.authorAvatarUrl
        authorId = cached.authorId
        authorUrlToken = cached.authorUrlToken
        authorIsFollowing = cached.authorIsFollowing
        authorIsSelf = cached.authorIsSelf
        exportSourceContent = cached.exportSourceContent
        when (val raw = cached.exportSourceContent) {
            is DataHolder.Answer -> {
                questionId = raw.question.id
                attachment = raw.attachment
                answerNextIds = raw.paginationInfo?.nextAnswerIds.orEmpty()
                val truncated = cached.canLoadFullContent ?: (raw.paidInfo != null || raw.contentNeedTruncated)
                fullContentAnchor = if (truncated) {
                    prepareAnswerBody(cached.sourceContent ?: raw.content, needsAnchor = true, stripPrompt = cached.sourceContent == null).anchor
                } else {
                    null
                }
                canLoadFullContent = fullContentAnchor != null
            }

            is DataHolder.Article -> {
                topics = raw.topics.orEmpty()
            }

            else -> {}
        }
        authorBadge = cached.authorBadge
        Snapshot.withMutableSnapshot {
            sourceContent = cached.sourceContent
            content = cached.content
            segmentCommentSnapshot = cached.segmentCommentSnapshot
            segmentInfos = cached.segmentInfos
        }
        voteUpCount = cached.voteUpCount
        voteUpState = cached.voteUpState
        votersTotal = cached.votersTotal
        commentCount = cached.commentCount
        createdAt = cached.createdAt
        updatedAt = cached.updatedAt
        ipInfo = cached.ipInfo
        endorsements = cached.endorsements
        hasLoaded = httpClient == null || cached.exportSourceContent != null || cached.content.isNotBlank()
        if (hasLoaded) previewHtml = null
    }

    val isFavorited: Boolean
        get() = collections.any { it.isFavorited }

    fun loadArticle(environment: ArticleLoadEnvironment, manual: Boolean = false) {
        if (!canLoadArticle) return
        // 只在发起时判断，避免首次加载写入正文后短暂显示刷新进度。
        loadState = if (manual && hasBody) LoadState.Refreshing else LoadState.Loading
        loadErrorText = null
        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) {
                    val (loadedContent, commentSnapshot) = fetchContentDetail(environment)
                    if (article.type == ArticleType.Answer) {
                        val answer = loadedContent as? DataHolder.Answer
                        if (answer != null) {
                            applyLoadedAnswer(environment, answer, commentSnapshot)
                        } else {
                            error(DomainStrings.articleUnavailable)
                        }
                    } else if (article.type == ArticleType.Article) {
                        val loadedArticle = loadedContent as? DataHolder.Article
                        if (loadedArticle != null) {
                            applyLoadedArticle(environment, loadedArticle, commentSnapshot)
                        } else {
                            error(DomainStrings.articleUnavailable)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("ArticleViewModel", "Failed to load content", e)
                loadErrorText = if (e is ZhihuLoginRequiredException || e is HttpStatusException) {
                    zhihuFetchFailureText(e)
                } else {
                    DomainStrings::articleUnavailable
                }
            } finally {
                loadState = LoadState.Idle
            }
        }
    }

    /** 拉取详情并捕获段落评论水位；加载期间账号切换或返回内容与当前页面不符时中止。 */
    private suspend fun fetchContentDetail(
        environment: ArticleLoadEnvironment,
    ): Pair<DataHolder.Content, SegmentCommentEvents.Snapshot> {
        val contentType = when (article.type) {
            ArticleType.Answer -> "answer"
            ArticleType.Article -> "article"
        }
        val account = environment.accountClient
        if (!account.load().login && !environment.allowGuestAccess) {
            account.reportLoginRequired()
            throw ZhihuLoginRequiredException()
        }
        val owner = httpClient
        return account.withCurrentOwnerOperation {
            val client = environment.httpClient()
            if (environment.accountClient !== account || client !== owner) throw CancellationException("加载期间账户已切换")
            val snapshot = withContext(Dispatchers.Main.immediate) {
                SegmentCommentEvents.capture(client, contentType, article.id.toString())
            }
            val detail = fetchZhihuContentDetail(article) { url, include ->
                if (!account.isCurrent || environment.accountClient !== account || environment.httpClient() !== client) throw CancellationException("加载期间账户已切换")
                environment.fetchJson(url, include)
            } ?: throw IllegalStateException(DomainStrings.articleUnavailable)
            currentCoroutineContext().ensureActive()
            if (!account.isCurrent || environment.accountClient !== account || environment.httpClient() !== client) {
                throw CancellationException("加载期间账户已切换")
            }
            check(
                when (detail) {
                    is DataHolder.Answer -> article.type == ArticleType.Answer && detail.id == article.id
                    is DataHolder.Article -> article.type == ArticleType.Article && detail.id == article.id
                    else -> false
                },
            ) { DomainStrings.articleUnavailable }
            detail to snapshot
        }
    }

    /** 把回答详情写入页面状态、记入浏览历史、接上回答切换导航，再拉社交文案和赞同者。 */
    private suspend fun applyLoadedAnswer(
        environment: ArticleLoadEnvironment,
        answer: DataHolder.Answer,
        commentSnapshot: SegmentCommentEvents.Snapshot,
    ) {
        exportSourceContent = answer
        title = answer.question.title
        authorName = answer.author.name
        authorId = answer.author.id
        authorUrlToken = answer.author.urlToken
        authorIsFollowing = answer.author.isFollowing
        authorIsSelf = answer.isMine
        val body = prepareAnswerBody(answer.content, needsAnchor = answer.paidInfo != null || answer.contentNeedTruncated)
        val renderedContent = applySegmentInfosToHtml(
            content = body.html,
            segmentInfos = answer.segmentInfos,
            sourceUrl = "https://www.zhihu.com/question/${answer.question.id}/answer/${answer.id}",
            contentId = answer.id.toString(),
            contentType = "answer",
        )
        Snapshot.withMutableSnapshot {
            fullContentAnchor = body.anchor
            canLoadFullContent = body.anchor != null
            sourceContent = body.html
            content = renderedContent
            segmentCommentSnapshot = commentSnapshot
            segmentInfos = answer.segmentInfos
            previewHtml = null
            hasLoaded = true
        }
        attachment = answer.attachment
        authorBio = answer.author.headline
        authorAvatarSrc = answer.author.avatarUrl
        authorBadge = answer.author.badgeV2.officialBadge()
        voteUpCount = answer.voteupCount
        votersTotal = answer.voteupCount
        commentCount = answer.commentCount
        questionId = answer.question.id
        answerNextIds = answer.paginationInfo?.nextAnswerIds.orEmpty()
        voteUpState = VoteUpState.from(answer.reaction?.relation?.vote)
        updatedAt = answer.updatedTime
        createdAt = answer.createdTime
        ipInfo = answer.ipInfo
        endorsements = answer.endorsementItems
        topics = emptyList()

        visit.recordOpen {
            environment.recordHistoryVisit(
                Article(
                    id = answer.id,
                    type = ArticleType.Answer,
                    title = answer.question.title,
                    authorName = answer.author.name,
                    authorBio = answer.author.headline,
                    avatarSrc = answer.author.avatarUrl,
                    excerpt = answer.excerpt,
                    authorId = answer.author.id,
                    authorUrlToken = answer.author.urlToken,
                    questionId = answer.question.id,
                ),
            )
            environment.recordContentOpenEvent(article, answer.question.id)
        }
        val navigator = withContext(Dispatchers.Main.immediate) {
            voteController.refreshAnswerVoters(environment)
            if (answerNavigationAttached) null else registerInAnswerNavigation(environment)
        }

        if (navigator == null) return
        withContext(Dispatchers.Main.immediate) {
            // 等待期间其他页面可能接管了导航，此时不为已失效的来源预取。
            if (navigator === environment.answerSwitchState.navigator) {
                if (navigator.currentAnswerIndex >= navigator.answerHistory.size - 1) {
                    navigator.prefetchNext(article.id)
                }
                navigator.prefetchPrevious()
            }
            answerNavigationAttached = true
        }
    }

    /**
     * 将当前回答登记到同问题的切换导航；收藏夹等外部来源保留原导航器。
     * 历史内切换回到同一回答时只更新缓存，不移动位置。
     */
    private fun registerInAnswerNavigation(environment: ArticleLoadEnvironment): AnswerNavigator? {
        val sharedData = environment.answerSwitchState
        if (sharedData.navigator !is CollectionAnswerNavigator) {
            val isSameQuestion = when (val existingNav = sharedData.navigator) {
                is QuestionAnswerNavigator -> existingNav.questionId == questionId
                is PaginationInfoNavigator -> existingNav.questionId == questionId
                else -> false
            }
            if (!isSameQuestion) {
                sharedData.navigator = QuestionAnswerNavigator(
                    questionId = questionId,
                    environment = environment,
                    displaySettings = environment::feedDisplaySettings,
                    readOpenedAnswerIds = environment::openedAnswerIds,
                )
            }
        }
        return sharedData.navigator?.also { it.pushAnswer(toCachedContent(sourceLabel = it.sourceName)) }
    }

    /** 把专栏文章详情写入页面状态并记入浏览历史。 */
    private suspend fun applyLoadedArticle(
        environment: ContentOpenEnvironment,
        article: DataHolder.Article,
        commentSnapshot: SegmentCommentEvents.Snapshot,
    ) {
        endorsements = emptyList()
        exportSourceContent = article
        title = article.title
        val renderedContent = applySegmentInfosToHtml(
            content = article.content,
            segmentInfos = article.segmentInfos,
            sourceUrl = "https://zhuanlan.zhihu.com/p/${article.id}",
            contentId = article.id.toString(),
            contentType = "article",
        )
        Snapshot.withMutableSnapshot {
            sourceContent = article.content
            content = renderedContent
            segmentCommentSnapshot = commentSnapshot
            segmentInfos = article.segmentInfos
            previewHtml = null
            hasLoaded = true
        }
        voteUpCount = article.voteupCount
        votersTotal = article.voteupCount
        commentCount = article.commentCount
        authorId = article.author.id
        authorUrlToken = article.author.urlToken
        authorIsFollowing = article.author.isFollowing
        authorIsSelf = article.isMine
        authorName = article.author.name
        authorBio = article.author.headline
        authorAvatarSrc = article.author.avatarUrl
        authorBadge = article.author.badgeV2.officialBadge()
        voteUpState = VoteUpState.from(article.reaction?.relation?.vote)
        updatedAt = article.updated
        createdAt = article.created
        ipInfo = article.ipInfo
        topics = article.topics.orEmpty()

        visit.recordOpen {
            environment.recordHistoryVisit(
                Article(
                    id = article.id,
                    type = ArticleType.Article,
                    title = article.title,
                    authorName = article.author.name,
                    authorBio = article.author.headline,
                    avatarSrc = article.author.avatarUrl,
                    excerpt = article.excerpt,
                    authorId = article.author.id,
                    authorUrlToken = article.author.urlToken,
                ),
            )
            environment.recordContentOpenEvent(this@ArticleViewModel.article)
        }
    }

    internal fun appendPaidContent(extraHtml: String) {
        val renderedExtra = applySegmentInfosToHtml(
            content = extraHtml,
            segmentInfos = segmentInfos.toList(),
            sourceUrl = "https://www.zhihu.com/question/$questionId/answer/${article.id}",
            contentId = article.id.toString(),
            contentType = "answer",
        )
        Snapshot.withMutableSnapshot {
            sourceContent = sourceContent?.plus(extraHtml)
            exportSourceContent = (exportSourceContent as? DataHolder.Answer)?.copy(content = sourceContent.orEmpty())
            content += renderedExtra
            canLoadFullContent = false
        }
    }

    fun loadFullContent(environment: ZhihuApiEnvironment) {
        val anchor = fullContentAnchor ?: return
        if (httpClient == null || isLoading || isLoadingFullContent || !canLoadFullContent || article.type != ArticleType.Answer) return
        val account = environment.accountClient
        val owner = httpClient
        isLoadingFullContent = true
        viewModelScope.launch {
            try {
                val url = "https://www.zhihu.com/appview/v2/answer/${article.id}"
                val response = environment
                    .get(url) {
                        if (!account.isCurrent || environment.accountClient !== account || environment.httpClient() !== owner) throw CancellationException("加载期间账户已切换")
                    }.raiseForStatus()
                val html = response.bodyAsText()
                val failure = classifyHttpFailure(
                    HttpFailureRecord("display", 0, "GET", url, response.status.value, emptyMap(), environment.isLoggedIn, true, HttpFailureKind.FORBIDDEN),
                    response.headers[HttpHeaders.Location],
                    html,
                )
                if (failure.kind == HttpFailureKind.LOGIN_REQUIRED) {
                    throw ZhihuLoginRequiredException()
                }
                val extraHtml = paidContentAfterAnchor(html, anchor)
                currentCoroutineContext().ensureActive()
                if (!account.isCurrent || environment.accountClient !== account || environment.httpClient() !== owner) throw CancellationException("加载期间账户已切换")
                if (extraHtml == null) {
                    userMessages.showShortMessage(DomainStrings.paidContentUnavailable)
                    return@launch
                }
                appendPaidContent(extraHtml)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.e("ArticleViewModel", "Failed to load full content", e)
                userMessages.showShortMessage(zhihuFetchFailureMessage(e))
            } finally {
                isLoadingFullContent = false
            }
        }
    }

    fun toggleFavorite(collectionId: String, remove: Boolean, environment: ZhihuApiEnvironment) {
        collectionsController.toggleFavorite(collectionId, remove, environment)
    }

    fun loadCollections(environment: ZhihuApiEnvironment) {
        collectionsController.loadCollections(environment)
    }

    fun createNewCollection(
        environment: ZhihuApiEnvironment,
        title: String,
        description: String = "",
        isPublic: Boolean = false,
    ) {
        collectionsController.createNewCollection(environment, title, description, isPublic)
    }

    fun toggleAuthorFollow(environment: ZhihuApiEnvironment) {
        authorFollowController.toggleAuthorFollow(environment)
    }

    fun toggleVoteUp(environment: ZhihuApiEnvironment, newState: VoteUpState) {
        if (!canVote || voteUpState == newState || httpClient !== environment.httpClient()) return
        voteController.toggleVoteUp(environment, newState)
    }

    fun loadMoreVoters(environment: ZhihuApiEnvironment, reset: Boolean = false) {
        voteController.loadMoreVoters(environment, reset)
    }

    suspend fun exportToImage(
        environment: ArticleExportContentEnvironment,
        includeAppAttribution: Boolean,
        width: ArticleExportImageWidth,
        onComplete: (Boolean) -> Unit,
    ) {
        exportController.exportToImage(environment, includeAppAttribution, width, onComplete)
    }

    suspend fun exportToImageWithComments(
        environment: ArticleExportContentEnvironment,
        commentCount: Int,
        includeAppAttribution: Boolean,
        width: ArticleExportImageWidth,
        onComplete: (Boolean) -> Unit,
    ) {
        exportController.exportToImageWithComments(environment, commentCount, includeAppAttribution, width, onComplete)
    }

    suspend fun exportToPdf(
        environment: ArticleExportContentEnvironment,
        includeAppAttribution: Boolean,
        onComplete: (Boolean) -> Unit,
    ) {
        exportController.exportToPdf(environment, includeAppAttribution, onComplete)
    }

    suspend fun exportToHtml(
        environment: ArticleExportContentEnvironment,
        includeAppAttribution: Boolean,
        onComplete: (Boolean) -> Unit,
    ) {
        exportController.exportToHtml(environment, includeAppAttribution, onComplete)
    }

    fun convertToMarkdown(): String = exportController.convertToMarkdown()

    suspend fun exportToClipboard(environment: ClipboardEnvironment): Boolean =
        exportController.exportToClipboard(environment)
}
