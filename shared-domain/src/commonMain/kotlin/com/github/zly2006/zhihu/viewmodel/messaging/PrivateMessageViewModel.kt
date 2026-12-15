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

package com.github.zly2006.zhihu.viewmodel.messaging

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.data.MobileNotificationAuthor
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.data.ZhihuPrivateMessage
import com.github.zly2006.zhihu.data.ZhihuPrivateMessageDeleteResponse
import com.github.zly2006.zhihu.data.ZhihuPrivateMessagePage
import com.github.zly2006.zhihu.data.ZhihuPrivateMessageWithdrawResponse
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.DisplayFailure
import com.github.zly2006.zhihu.util.ZhihuMessageBodyEncryptor
import com.github.zly2006.zhihu.util.confirmedZhihuJson
import com.github.zly2006.zhihu.util.signZhihuMobileRequest
import com.github.zly2006.zhihu.viewmodel.MobileHomeFeedEnvironment
import com.github.zly2006.zhihu.viewmodel.NotificationPaginationViewModel
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.confirmedSend
import com.github.zly2006.zhihu.viewmodel.sendFailureText
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.formUrlEncode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

class PrivateMessageViewModel(
    private val peerId: String,
) : NotificationPaginationViewModel<ZhihuPrivateMessage>() {
    override val initialUrl = "$MOBILE_PRIVATE_MESSAGE_URL?limit=20&sender_id=$peerId"

    var peer: MobileNotificationAuthor? by mutableStateOf(null)
        private set

    var isSending by mutableStateOf(false)
        private set

    var sendError: String? by mutableStateOf(null)
        private set

    var isMutating by mutableStateOf(false)
        private set

    var mutationError: String? by mutableStateOf(null)
        private set

    // 已确认的单条写入覆盖同一账号 VM 的所有读取路径，迟到的旧页不能恢复旧正文。
    private val deletedMessageIds = mutableSetOf<String>()
    private val withdrawnMessages = mutableMapOf<String, String>()

    private var isRefreshingLatest = false
    private var refreshGeneration = 0
    private var refreshingFirstPage = false
    private var retainedHistoryPaging: ZhihuPaging? = null

    // 发送确认只证明这一条消息存在，不能作为消息列表已连续同步的边界。
    private val pendingSentIds = mutableSetOf<String>()

    override fun onAccountChanged() {
        peer = null
        isSending = false
        sendError = null
        isMutating = false
        mutationError = null
        deletedMessageIds.clear()
        withdrawnMessages.clear()
        isRefreshingLatest = false
        refreshGeneration++
        refreshingFirstPage = false
        retainedHistoryPaging = null
        pendingSentIds.clear()
    }

    override fun refresh(environment: PaginationEnvironment) {
        useAccount(environment)
        refreshGeneration += 1
        isRefreshingLatest = false
        if (!isRefreshPending) retainedHistoryPaging = lastPaging
        refreshingFirstPage = true
        super.refresh(environment)
    }

    private fun applyMessageMutation(message: ZhihuPrivateMessage): ZhihuPrivateMessage? {
        if (message.id in deletedMessageIds) return null
        val withdrawnContent = withdrawnMessages[message.id] ?: return message
        return message.copy(isCanceled = true, content = withdrawnContent, plugin = null)
    }

    private suspend fun performMessageMutation(
        messages: List<ZhihuPrivateMessage>,
        environment: MobileHomeFeedEnvironment,
        failureMessage: String,
        action: suspend (HttpClient) -> Unit,
    ): Boolean {
        val client = useAccount(environment)
        if (isMutating || messages.isEmpty() || !isCurrentAccount(environment, client)) return false
        // 确认框属于它打开时的行；切号后同 ID 的新行不能接收旧确认。
        val current = allData.associateBy { it.id }
        if (messages.any { !it.canDelete || current[it.id] !== it }) return false
        isMutating = true
        mutationError = null
        return try {
            action(client)
            currentCoroutineContext().ensureActive()
            isCurrentAccount(environment, client)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isCurrentAccount(environment, client)) {
                mutationError = if (e is DisplayFailure) e.displayMessage() else failureMessage
            }
            false
        } finally {
            if (isCurrentAccount(environment, client)) isMutating = false
        }
    }

    suspend fun deleteMessages(messages: List<ZhihuPrivateMessage>, environment: MobileHomeFeedEnvironment): Boolean {
        val single = messages.singleOrNull()
        val failure = if (single != null) NotificationsStrings.privateDeleteFailed else NotificationsStrings.privateDeleteSelectedFailed
        return performMessageMutation(messages, environment, failure) { client ->
            val ids = messages.mapTo(linkedSetOf()) { it.id }
            val url = if (single != null) "$MOBILE_PRIVATE_MESSAGE_URL/${single.id.encodeURLPathPart()}" else "$MOBILE_PRIVATE_MESSAGE_URL/batch_delete"
            val form = if (single == null) {
                check(ids.none { ',' in it })
                Parameters.build { append("message_tokens", ids.joinToString(",")) }.formUrlEncode()
            } else {
                null
            }
            val cookies = environment.authenticatedCookies()
            val method = if (form == null) HttpMethod.Delete else HttpMethod.Post
            val response = requestForAccount(environment, client, url, method) {
                signZhihuMobileRequest(url, cookies, body = form.orEmpty())
                headers["X-Zse-93"] = "101_1_1.0"
                if (form != null) {
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(form)
                }
            }.confirmedZhihuJson(url, method) { failure } ?: throw DisplayFailure { failure }
            val result = ZhihuJson.decodeJson<ZhihuPrivateMessageDeleteResponse>(response)
            currentCoroutineContext().ensureActive()
            if (!isCurrentAccount(environment, client)) return@performMessageMutation
            check(result.isDeleted)
            deletedMessageIds += ids
            withdrawnMessages.keys.removeAll(ids)
            mutableData.removeAll { it.id in ids }
        }
    }

    suspend fun withdrawMessage(message: ZhihuPrivateMessage, environment: MobileHomeFeedEnvironment): Boolean =
        performMessageMutation(listOf(message), environment, NotificationsStrings.privateWithdrawFailed) { client ->
            val selfId = environment.accountClient
                .load()
                .profile
                ?.id
                .orEmpty()
            if (!message.canWithdraw(selfId, Clock.System.now().epochSeconds)) {
                throw DisplayFailure { NotificationsStrings.privateWithdrawUnavailable }
            }
            val url = "$MOBILE_PRIVATE_MESSAGE_URL/actions/cancel"
            val form = Parameters.build { append("message_id", message.id) }.formUrlEncode()
            val cookies = environment.authenticatedCookies()
            val response = requestForAccount(environment, client, url, HttpMethod.Post) {
                contentType(ContentType.Application.FormUrlEncoded)
                signZhihuMobileRequest(url, cookies, body = form)
                headers["X-Zse-93"] = "101_1_1.0"
                setBody(form)
            }.confirmedZhihuJson(url, HttpMethod.Post, NotificationsStrings::privateWithdrawFailed)
                ?: throw DisplayFailure { NotificationsStrings.privateWithdrawFailed }
            val result = ZhihuJson.decodeJson<ZhihuPrivateMessageWithdrawResponse>(response)
            currentCoroutineContext().ensureActive()
            if (!isCurrentAccount(environment, client)) return@performMessageMutation
            check(result.success == true)
            withdrawnMessages[message.id] = result.content ?: NotificationsStrings.privateWithdrawn
            allData.indices.forEach { index ->
                val current = allData[index]
                if (current.id == message.id) mutableData[index] = checkNotNull(applyMessageMutation(current))
            }
        }

    suspend fun sendMessage(
        content: String,
        environment: MobileHomeFeedEnvironment,
    ): Boolean {
        val client = useAccount(environment)
        val cookies = environment.authenticatedCookies()
        if (content.isBlank() || isSending || !isCurrentAccount(environment, client)) return false

        isSending = true
        sendError = null
        return try {
            val encryptedBody = run {
                val form = Parameters
                    .build {
                        append("receiver_id", peerId)
                        append("content", content)
                        append("content_type", "0")
                        append("source_type", "message_list")
                    }.formUrlEncode()
                ZhihuMessageBodyEncryptor.encrypt(form)
            }
            val response = requestForAccount(environment, client, MOBILE_PRIVATE_MESSAGE_URL, HttpMethod.Post) {
                contentType(ContentType.Application.FormUrlEncoded)
                header("X-Zse-93", "101_1_1.0")
                signZhihuMobileRequest(
                    url = MOBILE_PRIVATE_MESSAGE_URL,
                    cookies = cookies,
                    body = encryptedBody,
                )
                setBody(encryptedBody)
            }
            currentCoroutineContext().ensureActive()
            if (!isCurrentAccount(environment, client)) return false
            val message = response.confirmedSend(ZhihuPrivateMessage.serializer())
            currentCoroutineContext().ensureActive()
            if (!isCurrentAccount(environment, client)) return false
            val visibleMessage = applyMessageMutation(message)
            if (visibleMessage != null && allData.none { it.stableId == message.stableId }) {
                mutableData.add(0, visibleMessage)
                pendingSentIds.add(message.stableId)
            }
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!isCurrentAccount(environment, client)) return false
            sendError = sendFailureText(e)()
            false
        } finally {
            if (isCurrentAccount(environment, client)) isSending = false
        }
    }

    private suspend fun loadMessagePage(
        environment: MobileHomeFeedEnvironment,
        client: HttpClient,
        url: String,
    ): JsonObject {
        val endpoint = url.replace("http://", "https://")
        val page = requestForAccount(environment, client, endpoint)
            .confirmedZhihuJson(endpoint, HttpMethod.Get, DomainStrings::networkFailed)
        if (page?.get("data") !is JsonArray) throw DisplayFailure { DomainStrings.invalidResponse }
        return page
    }

    /** 轮询保留历史分页，失败不打断当前会话。 */
    suspend fun refreshLatest(environment: MobileHomeFeedEnvironment) {
        val client = useAccount(environment)
        if (isLoading || isSending || isRefreshingLatest) return

        isRefreshingLatest = true
        val generation = refreshGeneration
        try {
            val knownIds = (allData.mapTo(mutableSetOf()) { it.stableId } + deletedMessageIds) - pendingSentIds
            val incoming = mutableListOf<ZhihuPrivateMessage>()
            val visitedUrls = mutableSetOf<String>()
            var pageUrl = initialUrl
            var firstPagePaging: ZhihuPaging? = null

            while (true) {
                val json = loadMessagePage(environment, client, pageUrl)
                currentCoroutineContext().ensureActive()
                if (generation != refreshGeneration || !isCurrentAccount(environment, client)) return
                val page = ZhihuJson.decodeJson<ZhihuPrivateMessagePage>(json)
                if (firstPagePaging == null) firstPagePaging = page.paging
                incoming += page.data

                val overlapsKnownMessage = page.data.any { it.stableId in knownIds }
                val nextUrl = page.paging.next
                if (knownIds.isEmpty() || overlapsKnownMessage || page.paging.isEnd) {
                    break
                }
                if (nextUrl.isBlank() || !visitedUrls.add(nextUrl)) return
                pageUrl = nextUrl
            }

            var olderMessageId: String? = null
            incoming
                .mapNotNull(::applyMessageMutation)
                .distinctBy(ZhihuPrivateMessage::stableId)
                .asReversed()
                .forEach { message ->
                    val existingIndex = allData.indexOfFirst { it.stableId == message.stableId }
                    val anchorIndex = olderMessageId?.let { id -> allData.indexOfFirst { it.stableId == id } }
                    if (existingIndex >= 0 && (anchorIndex == null || existingIndex == anchorIndex - 1)) {
                        if (allData[existingIndex] != message) mutableData[existingIndex] = message
                    } else {
                        val existing = if (existingIndex >= 0) mutableData.removeAt(existingIndex) else null
                        // 同秒消息也按服务端顺序插到更旧的消息前，保留未出现在本轮响应中的发送消息。
                        val insertionIndex = olderMessageId?.let { id -> allData.indexOfFirst { it.stableId == id } }
                            ?: allData.indexOfFirst { it.createdTime < message.createdTime }.takeIf { it >= 0 }
                            ?: allData.size
                        mutableData.add(insertionIndex, existing?.takeIf { it == message } ?: message)
                    }
                    olderMessageId = message.stableId
                }
            pendingSentIds.removeAll(incoming.map { it.stableId }.toSet())

            if (knownIds.isEmpty()) {
                lastPaging = firstPagePaging
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (generation == refreshGeneration && isCurrentAccount(environment, client)) {
                AppLog.e("PrivateMessageViewModel", "Failed to refresh latest private messages", e)
            }
        } finally {
            if (generation == refreshGeneration && isCurrentAccount(environment, client)) isRefreshingLatest = false
        }
    }

    override suspend fun fetchFeeds(environment: PaginationEnvironment) {
        val client = useAccount(environment)
        val generation = pagingGeneration
        val synchronizedIds = if (refreshingFirstPage) {
            (allData.mapTo(mutableSetOf()) { it.stableId } + deletedMessageIds) - pendingSentIds
        } else {
            emptySet()
        }
        try {
            coroutineScope {
                val peerRequest = if (peer == null) {
                    async {
                        // 辅助资料失败交回 await 处理，不能取消同级的消息请求。
                        try {
                            val url = "$MOBILE_PRIVATE_MESSAGE_USER_URL/$peerId"
                            val peerInfo = requestForAccount(environment, client, url)
                                .confirmedZhihuJson(url, HttpMethod.Get, DomainStrings::networkFailed)
                                ?: throw DisplayFailure { DomainStrings.invalidResponse }
                            Result.success(peerInfo)
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            Result.failure(error)
                        }
                    }
                } else {
                    null
                }
                val pageRequest = async {
                    loadMessagePage(environment, client, resolvePageUrl())
                }

                val json = pageRequest.await()
                currentCoroutineContext().ensureActive()
                if (generation != pagingGeneration || !isCurrentAccount(environment, client)) return@coroutineScope
                val page = ZhihuJson.decodeJson<ZhihuPrivateMessagePage>(json)
                val rawData = json.getValue("data").jsonArray
                if (refreshingFirstPage) {
                    val refreshData = page.data.toMutableList()
                    val visitedUrls = mutableSetOf(initialUrl)
                    var refreshPage = page
                    // 补齐到旧连续边界后，刷新首页才可作为轮询的同步边界。
                    while ((synchronizedIds.isNotEmpty() || retainedHistoryPaging != null) &&
                        !refreshPage.paging.isEnd &&
                        refreshPage.data.none { it.stableId in synchronizedIds }
                    ) {
                        val nextUrl = refreshPage.paging.next
                        if (nextUrl.isBlank() || !visitedUrls.add(nextUrl)) throw DisplayFailure { DomainStrings.messageMissingPage }
                        val nextJson = loadMessagePage(environment, client, nextUrl)
                        currentCoroutineContext().ensureActive()
                        if (generation != pagingGeneration || !isCurrentAccount(environment, client)) return@coroutineScope
                        refreshPage = ZhihuJson.decodeJson<ZhihuPrivateMessagePage>(nextJson)
                        refreshData.addAll(refreshPage.data)
                    }
                    val existing = allData.associateBy { it.stableId }
                    val pageData = refreshData.mapNotNull(::applyMessageMutation).distinctBy { it.stableId }.map { message ->
                        existing[message.stableId]?.takeIf { it == message } ?: message
                    }
                    val refreshedIds = pageData.mapTo(mutableSetOf()) { it.stableId }
                    val retainedTail = allData.filter { it.stableId !in refreshedIds }
                    val pendingMessages = retainedTail.filter { it.stableId in pendingSentIds }
                    mutableData.clear()
                    mutableData.addAll(pendingMessages)
                    mutableData.addAll(pageData)
                    mutableData.addAll(retainedTail.filter { it.stableId !in pendingSentIds })
                    isRefreshPending = false
                    lastPaging = retainedHistoryPaging ?: refreshPage.paging
                    retainedHistoryPaging = null
                    refreshingFirstPage = false
                    pendingSentIds.removeAll(refreshData.map { it.stableId }.toSet())
                } else {
                    val existingIds = allData.mapTo(mutableSetOf()) { it.stableId }
                    commitPage(environment, page.data.mapNotNull(::applyMessageMutation).filter { existingIds.add(it.stableId) }, rawData, page.paging)
                    pendingSentIds.removeAll(page.data.map { it.stableId }.toSet())
                }

                peerRequest?.let { request ->
                    runCatching {
                        val response = request.await().getOrThrow()
                        currentCoroutineContext().ensureActive()
                        if (generation == pagingGeneration && isCurrentAccount(environment, client)) {
                            peer = ZhihuJson.decodeJson<MobileNotificationAuthor>(response)
                        }
                    }.onFailure { error ->
                        if (error is CancellationException) throw error
                        if (generation == pagingGeneration && isCurrentAccount(environment, client)) {
                            AppLog.e("PrivateMessageViewModel", "Failed to load private-message peer", error)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (generation == pagingGeneration && isCurrentAccount(environment, client)) {
                errorHandle(e)
                environment.handleFetchFailure(this::class.simpleName, e)
            }
        }
    }
}

private const val MOBILE_PRIVATE_MESSAGE_URL = "https://api.zhihu.com/messages"
private const val MOBILE_PRIVATE_MESSAGE_USER_URL = "https://api.zhihu.com/messages/user"
