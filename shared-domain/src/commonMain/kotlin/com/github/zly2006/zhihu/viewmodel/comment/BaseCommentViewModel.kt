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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.github.zly2006.zhihu.account.CommentSender
import com.github.zly2006.zhihu.data.CommentSortOrder
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.signZhihuFetchRequest
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.ContentBlocklistEnvironment
import com.github.zly2006.zhihu.viewmodel.JsonPaginationViewModel
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import com.github.zly2006.zhihu.viewmodel.confirmedSend
import com.github.zly2006.zhihu.viewmodel.sendFailureText
import com.github.zly2006.zhihu.viewmodel.setCommentLiked
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer

abstract class BaseCommentViewModel(
    val article: NavDestination,
) : JsonPaginationViewModel<DataHolder.Comment>(serializer<DataHolder.Comment>()) {
    protected val commentsMap = mutableMapOf<String, CommentItem>()
    open val supportsSorting: Boolean get() = article !is SegmentCommentHolder && article !is CommentHolder
    var sortOrder by mutableStateOf(CommentSortOrder.SCORE)
    private var closedReason by mutableStateOf<String?>(null)
    val commentClosedMessage: String? get() = closedReason?.ifBlank { DomainStrings.commentsClosed }

    var hasLoaded by mutableStateOf(false)
        private set

    val isRefreshing: Boolean
        get() = isLoading && isRefreshPending

    override val isEnd: Boolean
        get() = commentClosedMessage != null || super.isEnd

    internal override fun resetForRefresh() {
        super.resetForRefresh()
        closedReason = null
    }

    override suspend fun fetchPageJson(environment: PaginationEnvironment, url: String): JsonObject? = environment.fetchCommentJson(url, include)

    override fun preparePageMetadata(json: JsonObject): () -> Unit {
        val status = json["comment_status"] as? JsonObject ?: return {}
        if (status["type"]?.jsonPrimitive?.intOrNull != 1) return {}
        val reason = status["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
        /** 关闭评论仍返回非终止空页，必须停止跟随 next；https://github.com/zly2006/zhihu-plus-plus/issues/758 */
        return { closedReason = reason }
    }

    override suspend fun prepareResponse(environment: PaginationEnvironment, data: List<DataHolder.Comment>, rawData: JsonArray): () -> Unit {
        val filtered = filterBlockedComments(environment, data)
        val mapped = buildMap {
            filtered.forEach { comment ->
                val item = createCommentItem(comment, article)
                put(comment.id, item)
                comment.childComments.forEach { put(it.id, createCommentItem(it, item.clickTarget?.article ?: article)) }
            }
        }
        val commit = super.prepareResponse(environment, emptyList(), rawData)
        return {
            if (isRefreshPending) commentsMap.clear()
            commit()
            val ids = allData.mapTo(hashSetOf()) { it.id }
            mutableData.addAll(filtered.filter { ids.add(it.id) })
            commentsMap.putAll(mapped)
            hasLoaded = true
        }
    }

    private suspend fun filterBlockedComments(
        environment: ContentBlocklistEnvironment,
        comments: List<DataHolder.Comment>,
    ): List<DataHolder.Comment> {
        val blockedUserIds = environment.blockedUserIds()
        if (blockedUserIds.isEmpty()) return comments
        return comments.mapNotNull { comment ->
            if (comment.author.id in blockedUserIds) {
                null
            } else {
                comment.copy(
                    childComments = comment.childComments.filterNot { it.author.id in blockedUserIds },
                )
            }
        }
    }

    abstract fun createCommentItem(comment: DataHolder.Comment, article: NavDestination): CommentItem

    fun changeSortOrder(newSortOrder: CommentSortOrder, environment: PaginationEnvironment) {
        if (supportsSorting && sortOrder != newSortOrder) {
            sortOrder = newSortOrder
            refresh(environment)
        }
    }

    fun submitComment(
        content: NavDestination,
        commentText: String,
        environment: ZhihuApiEnvironment,
        replyToCommentId: String? = null,
        images: List<CommentImageAttachment> = emptyList(),
        stickers: List<CommentSticker> = emptyList(),
        mentions: List<CommentMention> = emptyList(),
        syncToPin: Boolean = false,
        voiceId: String? = null,
        sender: CommentSender? = null,
        onFinished: () -> Unit = {},
        onSuccess: () -> Unit,
    ) {
        if (commentText.isBlank() && images.isEmpty() && stickers.isEmpty() && voiceId.isNullOrBlank()) {
            onFinished()
            return
        }
        val owner = environment.accountClient
        val thread = content as? CommentHolder
        val target = thread?.article ?: content
        errorText = null
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            var accepted = false
            var decoded = false
            try {
                if (sender != null && (images.isNotEmpty() || stickers.isNotEmpty() || !voiceId.isNullOrBlank())) {
                    throw DisplayFailure { DomainStrings.sendAsAttachmentOwner }
                }
                val body = target.buildSubmitCommentBody(commentText, replyToCommentId ?: thread?.commentId, images, stickers, mentions, syncToPin, voiceId)
                val hasVoice = !voiceId.isNullOrBlank()
                val url = if (hasVoice) target.submitCommentUrl.replace("https://www.zhihu.com/api/v4/", "https://api.zhihu.com/") else target.submitCommentUrl
                val viewer = if (sender != null) owner.httpClient() else null

                fun acceptComment(model: DataHolder.Comment, client: HttpClient) {
                    accepted = true
                    check(sender == null || model.author.id == sender.profile.id) { DomainStrings.commentAuthorMismatch }
                    if (sender == null || (!model.isVisibleOnlyToMyself && !model.reviewing)) {
                        /** 别的发送身份拥有的操作权限不能带入当前阅读账号。 */
                        mutableData.add(0, if (sender == null) model else model.copy(canDelete = false, canCollapse = false, liked = false, disliked = false))
                        if (target is SegmentCommentHolder) {
                            SegmentCommentEvents.notifyChanged(viewer ?: client, target, 1, ownComment = sender == null)
                        }
                    }
                    decoded = true
                }
                val requestBody: HttpRequestBuilder.() -> Unit = {
                    contentType(ContentType.Application.Json)
                    if (hasVoice) {
                        header("User-Agent", "com.zhihu.android/Futureve/11.12.0 Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Mobile Safari/537.36")
                        header("x-api-version", "3.1.8")
                        applyCommentAppHeaders()
                    }
                    setBody(body)
                }
                if (sender == null) {
                    val client = environment.httpClient()
                    val response = environment.post(url) {
                        if (!owner.isCurrent || environment.accountClient !== owner) throw CancellationException("发送期间账号已切换")
                        requestBody()
                    }
                    val comment = response.confirmedSend(DataHolder.Comment.serializer())
                    currentCoroutineContext().ensureActive()
                    if (owner.isCurrent) acceptComment(comment, client)
                } else {
                    owner.accountStore.commentIdentities.sendAs(owner, sender) { client, cookies ->
                        val response = client.post(url) {
                            requestBody()
                            signZhihuFetchRequest(cookies)
                        }
                        val comment = response.confirmedSend(DataHolder.Comment.serializer())
                        currentCoroutineContext().ensureActive()
                        if (owner.isCurrent) acceptComment(comment, client)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (owner.isCurrent) {
                    errorText = when {
                        decoded -> DomainStrings::commentSentRestoreFailed
                        accepted -> DomainStrings::commentSentAuthorMismatch
                        else -> sendFailureText(error)
                    }
                }
            } finally {
                try {
                    if (accepted && owner.isCurrent) onSuccess()
                } finally {
                    onFinished()
                }
            }
        }
    }

    private val pendingLikes = mutableStateSetOf<String>()

    fun isLikePending(commentId: String): Boolean = commentId in pendingLikes

    fun toggleLikeComment(
        commentData: DataHolder.Comment,
        environment: ZhihuApiEnvironment,
        onFailure: (String) -> Unit,
        onSuccess: (Boolean) -> Unit,
    ) {
        val commentId = commentData.id
        if (!pendingLikes.add(commentId)) return
        val owner = environment.accountClient
        val newLikeState = !commentData.liked
        viewModelScope.launch {
            try {
                environment.setCommentLiked(commentId, newLikeState)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (owner.isCurrent) onFailure(DomainStrings.operationFailed(e.message.orEmpty()))
                return@launch
            } finally {
                pendingLikes.remove(commentId)
            }
            onSuccess(newLikeState)
        }
    }

    fun deleteComment(
        commentData: DataHolder.Comment,
        environment: ZhihuApiEnvironment,
        onSuccess: () -> Unit,
        onFailure: (() -> String) -> Unit,
        ownComment: Boolean,
    ) {
        if (!commentData.canDelete) {
            onFailure { DomainStrings.commentDeleteDenied }
            return
        }

        val owner = environment.accountClient
        viewModelScope.launch {
            try {
                if (!owner.isCurrent) throw CancellationException("删除期间账号已切换")
                val requestClient = environment.httpClient()
                val response = environment.delete("https://www.zhihu.com/api/v4/comment_v5/comment/${commentData.id}") {
                    if (!owner.isCurrent || environment.accountClient !== owner || environment.httpClient() !== requestClient) throw CancellationException("删除期间账号已切换")
                }
                currentCoroutineContext().ensureActive()
                if (!owner.isCurrent || environment.accountClient !== owner || environment.httpClient() !== requestClient) throw CancellationException("删除期间账号已切换")
                if (response.status.isSuccess()) {
                    allData
                        .firstOrNull { it.id == commentData.id }
                        ?.childComments
                        ?.forEach { commentsMap.remove(it.id) }
                    mutableData.removeAll { it.id == commentData.id }
                    allData.indices.forEach { index ->
                        val parent = allData[index]
                        val remainingChildren = parent.childComments.filterNot { it.id == commentData.id }
                        if (remainingChildren.size != parent.childComments.size) {
                            mutableData[index] = parent.copy(
                                childComments = remainingChildren,
                                childCommentCount = (parent.childCommentCount - 1).coerceAtLeast(remainingChildren.size),
                            )
                        }
                    }
                    val segment = commentsMap.remove(commentData.id)?.clickTarget?.article as? SegmentCommentHolder
                        ?: article as? SegmentCommentHolder
                        ?: (article as? CommentHolder)?.article as? SegmentCommentHolder
                    segment?.let { SegmentCommentEvents.notifyChanged(requestClient, it, -1, ownComment) }
                    onSuccess()
                } else {
                    val status = response.status
                    onFailure { DomainStrings.deleteFailed(status) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onFailure { DomainStrings.deleteFailed(e.message.orEmpty()) }
            }
        }
    }
}
