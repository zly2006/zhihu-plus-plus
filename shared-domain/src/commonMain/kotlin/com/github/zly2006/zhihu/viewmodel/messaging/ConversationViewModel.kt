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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateMap
import com.github.zly2006.zhihu.account.ZhihuRequestProfile
import com.github.zly2006.zhihu.data.MOBILE_NOTIFICATION_MESSAGE_URL
import com.github.zly2006.zhihu.data.MobileNotificationColumnHead
import com.github.zly2006.zhihu.data.MobileNotificationMessageOverview
import com.github.zly2006.zhihu.data.MobileNotificationTimelineItem
import com.github.zly2006.zhihu.data.ZhihuJson
import com.github.zly2006.zhihu.data.ZhihuPaging
import com.github.zly2006.zhihu.i18n.NotificationsStrings
import com.github.zly2006.zhihu.navigation.Notification
import com.github.zly2006.zhihu.navigation.WriteAnswerChooser
import com.github.zly2006.zhihu.navigation.resolveContent
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.raiseForStatus
import com.github.zly2006.zhihu.util.signZhihuMobileRequest
import com.github.zly2006.zhihu.viewmodel.MobileHomeFeedEnvironment
import com.github.zly2006.zhihu.viewmodel.NotificationPaginationViewModel
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.notification.INVITATION_ENTRY_NAME
import com.github.zly2006.zhihu.viewmodel.notification.MobileNotificationCategory
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.formUrlEncode
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlin.coroutines.cancellation.CancellationException

class ConversationViewModel : NotificationPaginationViewModel<MobileNotificationTimelineItem>() {
    enum class ConversationAction {
        Pin,
        Mute,
        Delete,
    }

    private class ConversationRevisions {
        var pin = 0
        var mute = 0
        var delete = 0
    }

    override val initialUrl = "$MOBILE_NOTIFICATION_MESSAGE_URL?limit=20"

    val categoryUnreadCounts = SnapshotStateMap<MobileNotificationCategory, Int>()

    var invitation: MobileNotificationColumnHead? by mutableStateOf(null)
        private set

    private var pendingConversationAction by mutableStateOf<Pair<String, ConversationAction>?>(null)
    val isConversationActionPending: Boolean get() = pendingConversationAction != null
    val deletingConversationId: String? get() = pendingConversationAction?.takeIf { it.second == ConversationAction.Delete }?.first

    var mutationError: String? by mutableStateOf(null)
        private set

    private var conversationMutationGeneration = 0
    private val conversationRevisions = mutableMapOf<String, ConversationRevisions>()

    /** 只用于四个分类的批量已读，不包含会话、邀请或首页总角标。 */
    val unreadCount: Int get() = categoryUnreadCounts.values.sum()

    init {
        MobileNotificationCategory.entries.forEach {
            categoryUnreadCounts[it] = 0
        }
    }

    override fun onAccountChanged() {
        categoryUnreadCounts.keys.forEach { categoryUnreadCounts[it] = 0 }
        invitation = null
        pendingConversationAction = null
        mutationError = null
        conversationMutationGeneration = 0
        conversationRevisions.clear()
    }

    suspend fun deleteConversation(notification: MobileNotificationTimelineItem, environment: MobileHomeFeedEnvironment): Boolean =
        changeConversation(notification, environment, ConversationAction.Delete)

    suspend fun changeConversation(
        notification: MobileNotificationTimelineItem,
        environment: MobileHomeFeedEnvironment,
        action: ConversationAction,
    ): Boolean {
        if (isConversationActionPending || !environment.accountClient.isCurrent || !environment.isLoggedIn) return false
        val client = environment.httpClient(ZhihuRequestProfile.Mobile)
        if (!isCurrentAccount(environment, client) || allData.none { it === notification }) return false
        val info = notification.actionInfo
        val enable = when (action) {
            ConversationAction.Pin -> {
                if (!notification.canPinConversation) return false
                info?.isTop == false
            }

            ConversationAction.Mute -> {
                if (!notification.canMuteConversation) return false
                info?.muteStatus == false
            }

            ConversationAction.Delete -> {
                if (!notification.canDeleteConversation) return false
                false
            }
        }

        pendingConversationAction = notification.id to action
        mutationError = null
        return try {
            val id = notification.id.encodeURLPathPart()
            val value = if (enable) 1 else 0
            val (url, method, payload) = when (action) {
                ConversationAction.Pin -> {
                    val form = Parameters.build { append("on_top", value.toString()) }.formUrlEncode()
                    Triple("https://api.zhihu.com/notifications/v3/object/$id/top", HttpMethod.Put, form)
                }

                ConversationAction.Mute -> {
                    val json = JsonObject(mapOf("value" to JsonPrimitive(value)))
                    Triple("https://api.zhihu.com/notifications/v3/message/mute/$id", HttpMethod.Post, json.toString())
                }

                ConversationAction.Delete -> {
                    Triple("https://api.zhihu.com/notifications/v3/object/$id", HttpMethod.Delete, null)
                }
            }
            val cookies = environment.authenticatedCookies()
            val body = requestForAccount(environment, client, url, method) {
                if (payload != null) {
                    contentType(if (action == ConversationAction.Pin) ContentType.Application.FormUrlEncoded else ContentType.parse("application/json;charset=UTF-8"))
                    setBody(payload)
                }
                signZhihuMobileRequest(url, cookies, body = payload)
                headers["X-Zse-93"] = "101_1_1.0"
            }.raiseForStatus().also { check(it.status.isSuccess()) }.bodyAsText()
            if (body.isNotBlank()) {
                val result = ZhihuJson.json.parseToJsonElement(body)
                check(action != ConversationAction.Delete || result is JsonObject)
                val error = (result as? JsonObject)?.get("error")
                check(error == null || error == JsonNull)
            }
            currentCoroutineContext().ensureActive()
            if (!isCurrentAccount(environment, client)) return false

            val revision = ++conversationMutationGeneration
            val revisions = conversationRevisions.getOrPut(notification.stableId, ::ConversationRevisions)
            when (action) {
                ConversationAction.Pin -> revisions.pin = revision
                ConversationAction.Mute -> revisions.mute = revision
                ConversationAction.Delete -> revisions.delete = revision
            }
            val index = allData.indexOfFirst { it.stableId == notification.stableId && it.id == notification.id }
            if (index >= 0) {
                Snapshot.withMutableSnapshot {
                    val current = allData[index]
                    val latestInfo = current.actionInfo ?: info
                    when (action) {
                        ConversationAction.Pin -> {
                            val pinned = current.copy(actionInfo = checkNotNull(latestInfo).copy(isTop = enable))
                            if (enable && index > 0) {
                                mutableData.removeAt(index)
                                mutableData.add(0, pinned)
                            } else {
                                mutableData[index] = pinned
                            }
                        }

                        ConversationAction.Mute -> {
                            mutableData[index] = current.copy(actionInfo = checkNotNull(latestInfo).copy(muteStatus = enable))
                        }

                        ConversationAction.Delete -> {
                            mutableData.removeAt(index)
                        }
                    }
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isCurrentAccount(environment, client)) {
                mutationError = when (action) {
                    ConversationAction.Pin -> NotificationsStrings.privateConversationPinFailed
                    ConversationAction.Mute -> NotificationsStrings.privateConversationMuteFailed
                    ConversationAction.Delete -> NotificationsStrings.privateDeleteConversationFailed
                }
            }
            false
        } finally {
            if (isCurrentAccount(environment, client)) pendingConversationAction = null
        }
    }

    suspend fun resume(environment: PaginationEnvironment) {
        if (!environment.isLoggedIn) return
        val client = try {
            useAccount(environment)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorHandle(e)
            return
        }
        if (lastPaging == null) {
            loadFor(environment)
            return
        }
        val generation = pagingGeneration
        delay(300)
        if (generation == pagingGeneration && isCurrentAccount(environment, client)) {
            fetchConversations(environment, client, silent = true)
        }
    }

    override suspend fun fetchFeeds(environment: PaginationEnvironment) = fetchConversations(environment, useAccount(environment))

    private suspend fun fetchConversations(environment: PaginationEnvironment, client: HttpClient, silent: Boolean = false) {
        val generation = pagingGeneration
        val mutationGeneration = conversationMutationGeneration
        val firstPage = silent || lastPaging == null
        try {
            val url = if (firstPage) initialUrl else resolvePageUrl()
            val json = requestForAccount(environment, client, url.replace("http://", "https://")).raiseForStatus().body<JsonObject>()
            currentCoroutineContext().ensureActive()
            if (generation != pagingGeneration || !isCurrentAccount(environment, client)) return
            val page = ZhihuJson.decodeJson<MobileNotificationMessageOverview>(json)
            val replaceHead = silent || isRefreshPending
            val ids = if (replaceHead) mutableSetOf() else allData.mapTo(mutableSetOf()) { it.stableId }
            val existing = allData.associateBy { it.stableId }
            val pageData = page.data.mapNotNull { item ->
                val revisions = conversationRevisions[item.stableId]
                // 只屏蔽删除前发出的旧页，后续请求仍可带回新会话。
                if (item.type == "empty" || (revisions?.delete ?: 0) > mutationGeneration || !ids.add(item.stableId)) return@mapNotNull null
                val previous = existing[item.stableId]?.takeIf { it.id == item.id } ?: return@mapNotNull item
                val previousInfo = previous.actionInfo
                val pinChanged = (revisions?.pin ?: 0) > mutationGeneration
                val muteChanged = (revisions?.mute ?: 0) > mutationGeneration
                val current = if (previousInfo != null && (pinChanged || muteChanged)) {
                    val info = item.actionInfo ?: previousInfo
                    item.copy(
                        actionInfo = info.copy(
                            isTop = if (pinChanged) previousInfo.isTop else info.isTop,
                            muteStatus = if (muteChanged) previousInfo.muteStatus else info.muteStatus,
                        ),
                    )
                } else {
                    item
                }
                previous.takeIf { it == current } ?: current
            }
            val data = if (replaceHead) {
                (pageData + allData.filterNot { it.stableId in ids }).sortedByDescending { item ->
                    // 旧首屏也不能把刚置顶的会话移回原位。
                    val pinRevision = conversationRevisions[item.stableId]?.pin ?: 0
                    if (item.actionInfo?.isTop == true && pinRevision > mutationGeneration) pinRevision else 0
                }
            } else {
                pageData
            }
            if (silent) {
                Snapshot.withMutableSnapshot {
                    if (allData.toList() != data) {
                        mutableData.clear()
                        mutableData.addAll(data)
                    }
                    updateHeads(page)
                }
            } else {
                val rawData = json["data"]?.jsonArray ?: JsonArray(emptyList())
                commitPage(environment, data, rawData, page.paging ?: ZhihuPaging(isEnd = true, next = "")) {
                    if (firstPage) updateHeads(page)
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (!silent && generation == pagingGeneration && isCurrentAccount(environment, client)) {
                errorHandle(e)
                environment.handleFetchFailure(this::class.simpleName, e)
            }
        }
    }

    private fun updateHeads(page: MobileNotificationMessageOverview) {
        invitation = page.columnHead.firstOrNull { it.id == INVITATION_ENTRY_NAME }
            ?: page.columnHead.firstOrNull { column ->
                column.id.isBlank() &&
                    when (val route = column.targetLink.takeIf(String::isNotBlank)?.let(::resolveContent)) {
                        is Notification.Entry -> route.entryName == INVITATION_ENTRY_NAME
                        is WriteAnswerChooser -> route.defaultSelectedPage == 1 || column.title == "邀请回答"
                        else -> column.targetLink.isBlank() && column.title == "邀请回答"
                    }
            }
        val heads = page.head.associateBy { MobileNotificationCategory.fromHead(it) }
        MobileNotificationCategory.entries.forEach { category ->
            categoryUnreadCounts[category] = heads[category]?.unreadCount ?: 0
        }
    }

    suspend fun markAllAsRead(environment: MobileHomeFeedEnvironment): Boolean {
        val client = useAccount(environment)
        var succeeded = true
        for (category in MobileNotificationCategory.entries) {
            if (!isCurrentAccount(environment, client)) return false
            if ((categoryUnreadCounts[category] ?: 0) <= 0) continue
            try {
                val response = readAllForAccount(environment, client, category.entryName, category.readAllUrl)
                currentCoroutineContext().ensureActive()
                if (!isCurrentAccount(environment, client)) return false
                if (!response.status.isSuccess()) {
                    AppLog.e("ConversationViewModel", "Failed to mark ${category.entryName} notifications as read: ${response.status}")
                    succeeded = false
                } else {
                    categoryUnreadCounts[category] = 0
                    allData.indices.forEach { i ->
                        val item = allData[i]
                        if (item.isUnread && (item.listDestination as? Notification.Entry)?.entryName == category.entryName) {
                            mutableData[i] = item.asRead()
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (!isCurrentAccount(environment, client)) return false
                AppLog.e("ConversationViewModel", "Failed to mark ${category.entryName} notifications as read", e)
                succeeded = false
            }
        }
        return succeeded
    }
}
