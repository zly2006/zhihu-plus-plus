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

package com.github.zly2006.zhihu.viewmodel.notification

import androidx.compose.runtime.mutableStateMapOf
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.MobileNotificationTimelineItem
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.notification.NotificationSettingsStore
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.viewmodel.NotificationEnvironment
import com.github.zly2006.zhihu.viewmodel.NotificationPaginationViewModel
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.buildSubmitCommentBody
import com.github.zly2006.zhihu.viewmodel.comment.submitCommentUrl
import com.github.zly2006.zhihu.viewmodel.confirmedSend
import com.github.zly2006.zhihu.viewmodel.sendFailureText
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlin.coroutines.cancellation.CancellationException

class NotificationTimelineViewModel(
    val entryName: String,
    private val settingsStore: NotificationSettingsStore,
) : NotificationPaginationViewModel<MobileNotificationTimelineItem>() {
    override val initialUrl = buildString {
        append("$MOBILE_NOTIFICATION_TIMELINE_URL/$entryName?")
        if (entryName == INVITATION_ENTRY_NAME) {
            append("invite_with_time_slice=1&")
        }
        append("limit=20")
    }
    private var markedAsRead = false
    private val pendingCommentActions = mutableStateMapOf<String, Boolean>()

    override fun onAccountChanged() {
        markedAsRead = false
        pendingCommentActions.clear()
    }

    fun isCommentActionPending(commentId: String): Boolean = commentId in pendingCommentActions

    private suspend fun performCommentAction(
        environment: NotificationEnvironment,
        item: MobileNotificationTimelineItem,
        onFailure: (Exception) -> Unit = {},
        action: suspend (HttpClient, CommentHolder) -> Boolean,
    ): Boolean {
        val target = item.commentActionTarget ?: return false
        val client = environment.httpClient(ZhihuRequestProfile.Mobile)
        if (entryName != MobileNotificationCategory.Comment.entryName ||
            !isCurrentAccount(environment, client) ||
            isCommentActionPending(target.commentId) ||
            allData.none { it.stableId == item.stableId && it.commentActionTarget == target }
        ) {
            return false
        }
        pendingCommentActions[target.commentId] = true
        return try {
            action(client, target) && isCurrentAccount(environment, client)
        } catch (e: CancellationException) {
            throw e
        } catch (error: Exception) {
            if (isCurrentAccount(environment, client)) onFailure(error)
            false
        } finally {
            if (isCurrentAccount(environment, client)) pendingCommentActions.remove(target.commentId)
        }
    }

    suspend fun replyToComment(environment: NotificationEnvironment, item: MobileNotificationTimelineItem, text: String, onFailure: (String) -> Unit): Boolean {
        if (text.isBlank()) return false
        return performCommentAction(environment, item, onFailure = { onFailure(sendFailureText(it)()) }) { _, target ->
            val response = environment.post(target.article.submitCommentUrl) {
                contentType(ContentType.Application.Json)
                setBody(target.article.buildSubmitCommentBody(text, target.commentId))
            }
            response.confirmedSend(DataHolder.Comment.serializer())
            true
        }
    }

    suspend fun toggleCommentLike(environment: NotificationEnvironment, item: MobileNotificationTimelineItem): Boolean {
        val wasLiked = item.extraAction?.data?.voting ?: return false
        return performCommentAction(environment, item) { client, target ->
            if (allData.none { it.stableId == item.stableId && it.extraAction?.data?.voting == wasLiked }) return@performCommentAction false
            val response = requestForAccount(environment, client, "https://api.zhihu.com/reaction/comments/${target.commentId}/like", if (wasLiked) HttpMethod.Delete else HttpMethod.Post)
            currentCoroutineContext().ensureActive()
            if (!response.status.isSuccess() || !isCurrentAccount(environment, client)) return@performCommentAction false
            allData.indices.forEach { i ->
                val row = allData[i]
                val extra = row.extraAction
                val data = extra?.data
                if (row.commentActionTarget == target && extra != null && data != null) {
                    mutableData[i] = row.copy(extraAction = extra.copy(data = data.copy(voting = !wasLiked)))
                }
            }
            true
        }
    }

    val readAllUrl: String
        get() = "$MOBILE_NOTIFICATION_TIMELINE_URL/$entryName/actions/readall"

    override suspend fun fetchFeeds(environment: PaginationEnvironment) {
        val client = useAccount(environment)
        val generation = pagingGeneration
        try {
            val url = lastPaging?.next ?: initialUrl
            val json = requestForAccount(environment, client, url.replace("http://", "https://")).raiseForStatus().body<JsonObject>()
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || !isCurrentAccount(environment, client)) return
            val rawData = json["data"]?.jsonArray ?: JsonArray(emptyList())
            val data = rawData.mapNotNull {
                try {
                    ZhihuJson.decodeJson<MobileNotificationTimelineItem>(it)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    environment.logDecodeFailure(this::class.simpleName, it, e)
                    null
                }
            }

            val paging = json["paging"]
                ?.let { ZhihuJson.decodeJson<ZhihuPaging>(it) }
                ?: ZhihuPaging(isEnd = true, next = "")
            if (lastPaging == null) markedAsRead = false
            val existingIds = if (isRefreshPending) mutableSetOf() else allData.mapTo(mutableSetOf()) { it.stableId }
            val newItems = data.filter { existingIds.add(it.stableId) }
            commitPage(environment, if (markedAsRead) newItems.map { it.asRead() } else newItems, rawData, paging)

            if (!markedAsRead && settingsStore.getAutoMarkAsReadEnabled()) {
                try {
                    val response = readAllForAccount(environment, client, entryName, readAllUrl)
                    currentCoroutineContext().ensureActive()
                    if (generation != pagingGeneration || !isCurrentAccount(environment, client)) return
                    markedAsRead = response.status.isSuccess()
                    if (markedAsRead) {
                        allData.indices.forEach { i -> if (allData[i].isUnread) mutableData[i] = allData[i].asRead() }
                    } else {
                        AppLog.e("NotificationTimelineViewModel", "Failed to mark $entryName notifications as read: ${response.status}")
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (generation == pagingGeneration && isCurrentAccount(environment, client)) {
                        AppLog.e("NotificationTimelineViewModel", "Failed to mark $entryName notifications as read", e)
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
